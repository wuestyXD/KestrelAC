package dev.kestrel.packet;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.PacketType.Play.Client;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.EnumWrappers.EntityUseAction;
import com.comphenix.protocol.wrappers.BlockPosition;
import com.comphenix.protocol.wrappers.EnumWrappers.PlayerDigType;
import com.comphenix.protocol.wrappers.MovingObjectPositionBlock;
import com.comphenix.protocol.wrappers.WrappedEnumEntityUseAction;
import dev.kestrel.KestrelAC;
import dev.kestrel.checks.combat.AntiKnockbackCheck;
import dev.kestrel.checks.combat.FastBowCheck;
import dev.kestrel.checks.combat.KillAuraCheck;
import dev.kestrel.checks.combat.ReachCheck;
import dev.kestrel.checks.movement.ElytraCheck;
import dev.kestrel.checks.movement.FlightCheck;
import dev.kestrel.checks.movement.JesusCheck;
import dev.kestrel.checks.movement.NoFallCheck;
import dev.kestrel.checks.movement.PhaseCheck;
import dev.kestrel.checks.movement.SpeedCheck;
import dev.kestrel.checks.movement.SpiderCheck;
import dev.kestrel.checks.movement.TimerCheck;
import dev.kestrel.checks.player.BadPacketsCheck;
import dev.kestrel.checks.player.FastPlaceCheck;
import dev.kestrel.checks.player.InventoryMoveCheck;
import dev.kestrel.checks.player.ScaffoldCheck;
import dev.kestrel.data.PlayerData;
import dev.kestrel.utils.PacketValidator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/**
 * Packet entry point. Packet fields are read on the Netty thread into immutable actions and then
 * processed in exact arrival order on the main thread once per tick. No check runs off-thread and
 * no packet object is touched after the listener callback returns.
 */
public class PacketManager {
   private static final int MAX_QUEUED_ACTIONS = 512;
   private final KestrelAC plugin;
   private final KillAuraCheck killAura;
   private final ReachCheck reach;
   private final FastBowCheck fastBow;
   private final AntiKnockbackCheck antiKnockback;
   private final FlightCheck flight;
   private final ElytraCheck elytra;
   private final SpeedCheck speed;
   private final JesusCheck jesus;
   private final SpiderCheck spider;
   private final NoFallCheck noFall;
   private final PhaseCheck phase;
   private final TimerCheck timer;
   private final FastPlaceCheck fastPlace;
   private final BadPacketsCheck badPackets;
   private final ScaffoldCheck scaffold;
   private final InventoryMoveCheck inventoryMove;
   private final Map<UUID, ActionQueue<RawAction>> actionQueues = new ConcurrentHashMap<>();
   private BukkitTask actionTask;

   public PacketManager(KestrelAC plugin) {
      this.plugin = plugin;
      this.killAura = new KillAuraCheck(plugin);
      this.reach = new ReachCheck(plugin);
      this.fastBow = new FastBowCheck(plugin);
      this.antiKnockback = new AntiKnockbackCheck(plugin);
      this.flight = new FlightCheck(plugin);
      this.elytra = new ElytraCheck(plugin);
      this.speed = new SpeedCheck(plugin);
      this.jesus = new JesusCheck(plugin);
      this.spider = new SpiderCheck(plugin);
      this.noFall = new NoFallCheck(plugin);
      this.phase = new PhaseCheck(plugin);
      this.timer = new TimerCheck(plugin);
      this.fastPlace = new FastPlaceCheck(plugin);
      this.badPackets = new BadPacketsCheck(plugin);
      this.scaffold = new ScaffoldCheck(plugin);
      this.inventoryMove = new InventoryMoveCheck(plugin);
      this.register();
      this.startProcessor();
      this.plugin.getLogger().info("[Packets] Registered ordered packet listeners (main-thread processing).");
   }

   private ActionQueue<RawAction> queue(UUID uuid) {
      return this.actionQueues.computeIfAbsent(uuid, key -> new ActionQueue<>(MAX_QUEUED_ACTIONS));
   }

   private void register() {
      ProtocolManager pm = ProtocolLibrary.getProtocolManager();
      pm.addPacketListener(new PacketAdapter(this.plugin, ListenerPriority.MONITOR, Client.POSITION, Client.POSITION_LOOK, Client.LOOK) {
         public void onPacketReceiving(PacketEvent e) {
            Player player = e.getPlayer();
            if (player == null || !player.isOnline()) {
               return;
            }

            PacketType type = e.getPacketType();
            boolean hasPos = type == Client.POSITION || type == Client.POSITION_LOOK;
            boolean hasRot = type == Client.POSITION_LOOK || type == Client.LOOK;
            double x = 0.0;
            double y = 0.0;
            double z = 0.0;
            float yaw = 0.0F;
            float pitch = 0.0F;
            boolean onGround;
            try {
               if (hasPos) {
                  x = (Double)e.getPacket().getDoubles().read(0);
                  y = (Double)e.getPacket().getDoubles().read(1);
                  z = (Double)e.getPacket().getDoubles().read(2);
               }

               if (hasRot) {
                  yaw = (Float)e.getPacket().getFloat().read(0);
                  pitch = (Float)e.getPacket().getFloat().read(1);
               }

               onGround = Boolean.TRUE.equals(e.getPacket().getBooleans().read(0));
            } catch (Throwable parseError) {
               PacketManager.this.warnParse("movement", parseError);
               return;
            }
            boolean invalidPosition = hasPos && !isValidPosition(x, y, z);
            boolean invalidRotation = hasRot && !isValidRotation(yaw, pitch);
            long now = System.currentTimeMillis();
            ActionQueue<RawAction> queue = PacketManager.this.queue(player.getUniqueId());
            if (invalidPosition || invalidRotation) {
               queue.offer(new InvalidMoveAction(hasPos ? x : 0.0, hasPos ? y : 0.0, hasPos ? z : 0.0, hasRot ? yaw : 0.0F, hasRot ? pitch : 0.0F));
               return;
            }

            queue.offer(new MoveAction(hasPos, hasRot, x, y, z, yaw, pitch, onGround, now));
         }
      });
      boolean modernInteract = isModernInteractProtocol();
      PacketType attackPacket = resolveAttackPacketType();
      if (attackPacket != null) {
         this.plugin.getLogger().info("[Packets] Attack listener bound to " + resolveAttackPacketName() + ".");
         pm.addPacketListener(new PacketAdapter(this.plugin, ListenerPriority.MONITOR, attackPacket) {
            public void onPacketReceiving(PacketEvent e) {
               Player player = e.getPlayer();
               if (player == null || !player.isOnline()) {
                  return;
               }

               Integer entityId = readAttackEntityId(e);
               if (entityId != null) {
                  PacketManager.this.queue(player.getUniqueId()).offer(new AttackAction(entityId));
               }
            }
         });
      } else if (!modernInteract) {
         this.registerLegacyUseEntityListener(pm);
      } else {
         this.plugin.getLogger().severe("[Packets] Could not resolve the attack packet on this server version; combat checks are disabled.");
      }

      PacketType playerCommandPacket = resolvePlayerCommandPacketType();
      if (playerCommandPacket != null) {
         pm.addPacketListener(new PacketAdapter(this.plugin, ListenerPriority.MONITOR, playerCommandPacket) {
            public void onPacketReceiving(PacketEvent e) {
               Player player = e.getPlayer();
               if (player == null || !player.isOnline() || e.getPacket().getHandle() == null) {
                  return;
               }

               try {
                  Object handle = e.getPacket().getHandle();
                  Object action;
                  try {
                     action = handle.getClass().getMethod("getAction").invoke(handle);
                  } catch (NoSuchMethodException ignored) {
                     action = handle.getClass().getMethod("action").invoke(handle);
                  }

                  if (String.valueOf(action).endsWith("START_FALL_FLYING")) {
                     PacketManager.this.queue(player.getUniqueId()).offer(new FallFlyingAction(System.currentTimeMillis()));
                  }
               } catch (Throwable ignored) {
               }
            }
         });
      }

      pm.addPacketListener(new PacketAdapter(this.plugin, ListenerPriority.MONITOR, Client.USE_ITEM_ON) {
         public void onPacketReceiving(PacketEvent e) {
            Player player = e.getPlayer();
            if (player != null && player.isOnline()) {
               PacketManager.this.queue(player.getUniqueId()).offer(readUseItemOn(e));
            }
         }
      });
      pm.addPacketListener(new PacketAdapter(this.plugin, ListenerPriority.MONITOR, Client.BLOCK_DIG) {
         public void onPacketReceiving(PacketEvent e) {
            Player player = e.getPlayer();
            if (player == null || !player.isOnline()) {
               return;
            }

            PlayerDigType status = readDigType(e);
            if (status != null) {
               PacketManager.this.queue(player.getUniqueId()).offer(new DigAction(status));
            }
         }
      });
      pm.addPacketListener(new PacketAdapter(this.plugin, ListenerPriority.MONITOR, Client.WINDOW_CLICK) {
         public void onPacketReceiving(PacketEvent e) {
            Player player = e.getPlayer();
            if (player == null || !player.isOnline()) {
               return;
            }

            try {
               Material cursorType = Material.AIR;
               if (e.getPacket().getItemModifier().size() > 0) {
                  ItemStack cursor = e.getPacket().getItemModifier().read(0);
                  if (cursor != null) {
                     cursorType = cursor.getType();
                  }
               }

               PacketManager.this.queue(player.getUniqueId()).offer(new WindowClickAction(cursorType));
            } catch (Throwable parseError) {
               PacketManager.this.warnParse("window_click", parseError);
               PacketManager.this.queue(player.getUniqueId()).offer(new WindowClickAction(Material.AIR));
            }
         }
      });

      pm.addPacketListener(new PacketAdapter(this.plugin, ListenerPriority.MONITOR, Client.USE_ITEM) {
         public void onPacketReceiving(PacketEvent e) {
            Player player = e.getPlayer();
            if (player != null && player.isOnline()) {
               PacketManager.this.queue(player.getUniqueId()).offer(new UseItemAction());
            }
         }
      });
   }

   private void registerLegacyUseEntityListener(ProtocolManager pm) {
      pm.addPacketListener(new PacketAdapter(this.plugin, ListenerPriority.MONITOR, Client.USE_ENTITY) {
         public void onPacketReceiving(PacketEvent e) {
            Player player = e.getPlayer();
            if (player == null || !player.isOnline()) {
               return;
            }

            try {
               WrappedEnumEntityUseAction action = e.getPacket().getEnumEntityUseActions().read(0);
               if (action != null && action.getAction() == EntityUseAction.ATTACK && e.getPacket().getIntegers().size() > 0) {
                  Integer entityId = e.getPacket().getIntegers().read(0);
                  if (entityId != null) {
                     PacketManager.this.queue(player.getUniqueId()).offer(new AttackAction(entityId));
                  }
               }
            } catch (Throwable parseError) {
               PacketManager.this.warnParse("use_entity", parseError);
            }
         }
      });
   }

   private static UseItemOnAction readUseItemOn(PacketEvent event) {
      try {
         if (event.getPacket().getMovingBlockPositions().size() > 0) {
            MovingObjectPositionBlock moving = event.getPacket().getMovingBlockPositions().read(0);
            if (moving != null && moving.getBlockPosition() != null) {
               BlockPosition pos = moving.getBlockPosition();
               String face = moving.getDirection() == null ? "UP" : moving.getDirection().name();
               return new UseItemOnAction(pos.getX(), pos.getY(), pos.getZ(), face);
            }
         }
      } catch (Throwable ignored) {
      }

      Object handle = event.getPacket().getHandle();
      if (handle != null) {
         try {
            Object hit = null;
            try {
               hit = handle.getClass().getMethod("hitResult").invoke(handle);
            } catch (NoSuchMethodException ignored) {
               try {
                  hit = handle.getClass().getMethod("getHitResult").invoke(handle);
               } catch (NoSuchMethodException ignoredToo) {
               }
            }

            if (hit != null) {
               Object pos = hit.getClass().getMethod("getBlockPos").invoke(hit);
               int x;
               int y;
               int z;
               try {
                  x = ((Number)pos.getClass().getMethod("getX").invoke(pos)).intValue();
                  y = ((Number)pos.getClass().getMethod("getY").invoke(pos)).intValue();
                  z = ((Number)pos.getClass().getMethod("getZ").invoke(pos)).intValue();
               } catch (NoSuchMethodException ignored) {
                  java.lang.reflect.Field fx = pos.getClass().getDeclaredField("x");
                  java.lang.reflect.Field fy = pos.getClass().getDeclaredField("y");
                  java.lang.reflect.Field fz = pos.getClass().getDeclaredField("z");
                  fx.setAccessible(true);
                  fy.setAccessible(true);
                  fz.setAccessible(true);
                  x = fx.getInt(pos);
                  y = fy.getInt(pos);
                  z = fz.getInt(pos);
               }

               String face = String.valueOf(hit.getClass().getMethod("getDirection").invoke(hit));
               return new UseItemOnAction(x, y, z, face);
            }
         } catch (Throwable ignored) {
         }
      }

      return new UseItemOnAction(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, null);
   }

   private static Integer readAttackEntityId(PacketEvent event) {
      Object handle = event.getPacket().getHandle();
      if (handle != null) {
         try {
            Object value = handle.getClass().getMethod("entityId").invoke(handle);
            if (value instanceof Number number) {
               return number.intValue();
            }
         } catch (Throwable ignored) {
         }

         try {
            Object value = handle.getClass().getMethod("getEntityId").invoke(handle);
            if (value instanceof Number number) {
               return number.intValue();
            }
         } catch (Throwable ignored) {
         }

         try {
            java.lang.reflect.Field field = handle.getClass().getDeclaredField("entityId");
            field.setAccessible(true);
            Object value = field.get(handle);
            if (value instanceof Number number) {
               return number.intValue();
            }
         } catch (Throwable ignored) {
         }
      }

      try {
         if (event.getPacket().getIntegers().size() > 0) {
            return event.getPacket().getIntegers().read(0);
         }
      } catch (Throwable ignored) {
      }

      return null;
   }

   private static PlayerDigType readDigType(PacketEvent event) {
      Object handle = event.getPacket().getHandle();
      if (handle != null) {
         try {
            Object action = handle.getClass().getMethod("getAction").invoke(handle);
            if (action instanceof Enum<?> value) {
               return PlayerDigType.valueOf(value.name());
            }
         } catch (Throwable ignored) {
         }
      }

      try {
         if (event.getPacket().getPlayerDigTypes().size() > 0) {
            return event.getPacket().getPlayerDigTypes().read(0);
         }
      } catch (Throwable ignored) {
      }

      return null;
   }

   private void warnParse(String packet, Throwable error) {
      if (this.plugin.getKestrelConfig().isDebug()) {
         this.plugin.getLogger().warning("[Packets] Failed to read " + packet + ": " + error);
      }
   }

   private static boolean isValidPosition(double x, double y, double z) {
      return Double.isFinite(x)
         && Double.isFinite(y)
         && Double.isFinite(z)
         && Math.abs(x) <= 3.0E7
         && Math.abs(z) <= 3.0E7
         && Math.abs(y) <= 2.0E7;
   }

   private static boolean isValidRotation(float yaw, float pitch) {
      return Float.isFinite(yaw) && Float.isFinite(pitch) && pitch >= -90.01F && pitch <= 90.01F;
   }

   private static String resolveAttackPacketName() {
      try {
         return Class.forName("net.minecraft.network.protocol.game.ServerboundAttackPacket").getSimpleName();
      } catch (Throwable ignored) {
         return "ATTACK";
      }
   }

   private static boolean isModernInteractProtocol() {
      try {
         Class<?> interact = Class.forName("net.minecraft.network.protocol.game.ServerboundInteractPacket");
         for (java.lang.reflect.Field field : interact.getDeclaredFields()) {
            if (field.getName().equals("action")) {
               return false;
            }
         }

         return true;
      } catch (Throwable ignored) {
         return false;
      }
   }

   private static PacketType resolveAttackPacketType() {
      try {
         Class<?> modern = Class.forName("net.minecraft.network.protocol.game.ServerboundAttackPacket");
         return PacketType.fromClass(modern);
      } catch (Throwable ignored) {
      }

      try {
         java.lang.reflect.Field field = PacketType.Play.Client.class.getField("ATTACK");
         Object value = field.get(null);
         if (value instanceof PacketType type) {
            return type;
         }
      } catch (Throwable ignored) {
      }

      try {
         return PacketType.findCurrent(PacketType.Protocol.PLAY, PacketType.Sender.CLIENT, "ATTACK");
      } catch (Throwable ignored) {
      }

      return null;
   }

   private static PacketType resolvePlayerCommandPacketType() {
      try {
         Class<?> clazz = Class.forName("net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket");
         return PacketType.fromClass(clazz);
      } catch (Throwable ignored) {
      }

      try {
         java.lang.reflect.Field field = PacketType.Play.Client.class.getField("ENTITY_ACTION");
         Object value = field.get(null);
         if (value instanceof PacketType type) {
            return type;
         }
      } catch (Throwable ignored) {
      }

      return null;
   }

   private void startProcessor() {
      this.actionTask = Bukkit.getScheduler().runTaskTimer(this.plugin, this::processQueues, 0L, 1L);
   }

   private void processQueues() {
      for (Player player : Bukkit.getOnlinePlayers()) {
         ActionQueue<RawAction> queue = this.actionQueues.get(player.getUniqueId());
         if (queue == null || queue.isEmpty()) {
            continue;
         }

         PlayerData data = this.plugin.getPlayerDataManager().get(player);
         if (data == null) {
            queue.clear();
            continue;
         }

         if (data.isFrozen()) {
            queue.clear();
            data.setLastSpeedTickNano(0L);
            continue;
         }

         int dropped = queue.takeDrops();
         if (dropped > 0) {
            data.addMovementDrops(dropped);
            data.markTeleport();
            if (this.plugin.getKestrelConfig().isDebug()) {
               this.plugin.getLogger().warning("[Packets] Dropped " + dropped + " queued packets for " + player.getName());
            }
         }

         List<RawAction> actions = queue.drain();
         if (!actions.isEmpty()) {
            this.processActions(player, data, actions);
         }
      }
   }

   private void processActions(Player player, PlayerData data, List<RawAction> actions) {
      Location previous = null;
      long lastPacketTime = data.getLastMovementPacketTime();
      long lastPositionTime = data.getLastPositionPacketTime();
      for (RawAction action : actions) {
         try {
            if (action instanceof MoveAction move) {
               Location base = previous != null ? previous : data.getLastLocation();
               if (base == null) {
                  base = player.getLocation();
               }

               double x = move.hasPos() ? move.x() : base.getX();
               double y = move.hasPos() ? move.y() : base.getY();
               double z = move.hasPos() ? move.z() : base.getZ();
               float yaw = move.hasRot() ? move.yaw() : base.getYaw();
               float pitch = move.hasRot() ? move.pitch() : base.getPitch();
               Location to = new Location(base.getWorld() != null ? base.getWorld() : player.getWorld(), x, y, z, yaw, pitch);
               data.setPing(player.getPing());
               long packetInterval = lastPacketTime <= 0L ? -1L : move.receivedAt() - lastPacketTime;
               long positionInterval = lastPositionTime <= 0L ? -1L : move.receivedAt() - lastPositionTime;
               Location from = base;
               data.updateMovement(to, yaw, pitch);
               data.updateBlockSnapshot(to);
               if (data.isMovementDebug() && this.plugin.getKestrelConfig().isDebug()) {
                  this.plugin
                     .getLogger()
                     .info(
                        "[Debug] "
                           + player.getName()
                           + " from="
                           + String.format("%.3f,%.3f,%.3f", from.getX(), from.getY(), from.getZ())
                           + " to="
                           + String.format("%.3f,%.3f,%.3f", to.getX(), to.getY(), to.getZ())
                           + " intervalMs=" + packetInterval
                           + " dy=" + String.format("%.3f", to.getY() - from.getY())
                           + " dxz=" + String.format("%.3f", Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ()))
                           + " ground=" + move.onGround()
                     );
               }

               double moveDistance = Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ());
               previous = to;
               lastPacketTime = move.receivedAt();
               if (move.hasPos()) {
                  lastPositionTime = move.receivedAt();
               }
               if (player.hasPermission("kestrel.bypass") || data.isWhitelisted()) {
                  continue;
               }

               if (move.hasPos()) {
                  this.timer.check(player, data, to, move.onGround(), positionInterval);
               }
               if (move.hasPos()) {
                  this.speed.checkPosition(player, data, to, moveDistance, move.receivedAt());
               }
               this.flight.check(player, data, to, from, move.onGround());
               this.elytra.checkMovement(player, data, to, from, move.onGround());
               this.jesus.check(player, data, to, move.onGround());
               this.spider.check(player, data, to, move.onGround());
               this.phase.check(player, data, to, move.onGround());
               this.noFall.checkMovement(player, data, to, from, move.onGround());
               if (data.isInventoryOpen()) {
                  this.inventoryMove.check(player, data);
               }

               if (this.plugin.getScriptManager() != null) {
                  this.plugin.getScriptManager().onMove(player, data, from, to, move.onGround(), packetInterval);
               }
               if (this.plugin.getExtensionManager() != null) {
                  this.plugin.getExtensionManager().onMove(player, data, from, to, move.onGround(), packetInterval);
               }
            } else if (action instanceof InvalidMoveAction invalid) {
               this.badPackets.check(player, data, invalid.x(), invalid.y(), invalid.z(), invalid.yaw(), invalid.pitch());
            } else if (action instanceof AttackAction attack) {
               data.setPing(player.getPing());
               this.badPackets.checkAttackEntityId(player, data, attack.entityId());
               this.killAura.checkAttack(player, data, attack.entityId());
               this.reach.checkAttack(player, data, attack.entityId());
               if (this.plugin.getScriptManager() != null) {
                  this.plugin.getScriptManager().onAttack(player, data, attack.entityId());
               }
               if (this.plugin.getExtensionManager() != null) {
                  this.plugin.getExtensionManager().onAttack(player, data, attack.entityId());
               }
            } else if (action instanceof UseItemOnAction useOn) {
               this.fastPlace.checkPlace(player, data, useOn.blockX(), useOn.blockY(), useOn.blockZ());
               this.scaffold.checkPlace(player, data, useOn.blockX(), useOn.blockY(), useOn.blockZ(), useOn.face());
               if (this.plugin.getScriptManager() != null) {
                  this.plugin.getScriptManager().onBlockPlace(player, data, useOn.blockX(), useOn.blockY(), useOn.blockZ(), useOn.face());
               }
               if (this.plugin.getExtensionManager() != null) {
                  this.plugin.getExtensionManager().onBlockPlace(player, data, useOn.blockX(), useOn.blockY(), useOn.blockZ(), useOn.face());
               }
            } else if (action instanceof DigAction dig) {
               if (this.plugin.getScriptManager() != null) {
                  this.plugin.getScriptManager().onBlockBreak(player, data, dig.status().name());
               }
               if (this.plugin.getExtensionManager() != null) {
                  this.plugin.getExtensionManager().onBlockBreak(player, data, dig.status().name());
               }
            } else if (action instanceof WindowClickAction click) {
               if (this.plugin.getScriptManager() != null) {
                  this.plugin.getScriptManager().onInventoryClick(player, data, click.cursorType().name());
               }
               if (this.plugin.getExtensionManager() != null) {
                  this.plugin.getExtensionManager().onInventoryClick(player, data, click.cursorType().name());
               }
            } else if (action instanceof FallFlyingAction fallFlying) {
               data.markGliding(fallFlying.receivedAt());
               this.elytra.checkFallFlying(player, data, fallFlying.receivedAt());
            } else if (action instanceof UseItemAction) {
               data.setBowDrawTick(this.plugin.getServer().getCurrentTick());
               long nowMs = System.currentTimeMillis();
               boolean holdingFirework = player.getInventory().getItemInMainHand().getType() == Material.FIREWORK_ROCKET
                  || player.getInventory().getItemInOffHand().getType() == Material.FIREWORK_ROCKET;
               if (holdingFirework) {
                  data.markElytraBoost(nowMs);
                  if (this.plugin.getKestrelConfig().isDebug()) {
                     this.plugin.getLogger().info("[Debug] useItem " + player.getName() + " firework gliding=" + player.isGliding() + " recent=" + data.isRecentlyGliding(nowMs, 2000L));
                  }
               }
               if (this.plugin.getScriptManager() != null) {
                  this.plugin.getScriptManager().onUseItem(player, data);
               }
               if (this.plugin.getExtensionManager() != null) {
                  this.plugin.getExtensionManager().onUseItem(player, data);
               }
            }
         } catch (Exception exception) {
            if (this.plugin.getKestrelConfig().isDebug()) {
               this.plugin.getLogger().warning("[Packets] " + player.getName() + " action " + action.getClass().getSimpleName() + " failed: " + exception);
            }
         }
      }

      data.setLastMovementPacketTime(lastPacketTime);
      data.setLastPositionPacketTime(lastPositionTime);
   }

   public void removePlayer(UUID uuid) {
      if (uuid != null) {
         this.actionQueues.remove(uuid);
         this.elytra.removePlayer(uuid);
         this.speed.removePlayer(uuid);
         if (this.plugin.getScriptManager() != null) {
            this.plugin.getScriptManager().clearPlayer(uuid);
         }
      }
   }

   public void shutdown() {
      if (this.actionTask != null) {
         this.actionTask.cancel();
         this.actionTask = null;
      }

      this.actionQueues.clear();
      ProtocolLibrary.getProtocolManager().removePacketListeners(this.plugin);
   }

   private sealed interface RawAction permits MoveAction, InvalidMoveAction, AttackAction, UseItemOnAction, DigAction, WindowClickAction, UseItemAction, FallFlyingAction {
   }

   private record MoveAction(boolean hasPos, boolean hasRot, double x, double y, double z, float yaw, float pitch, boolean onGround, long receivedAt) implements RawAction {
   }

   private record InvalidMoveAction(double x, double y, double z, float yaw, float pitch) implements RawAction {
   }

   private record AttackAction(int entityId) implements RawAction {
   }

   private record UseItemOnAction(int blockX, int blockY, int blockZ, String face) implements RawAction {
   }

   private record DigAction(PlayerDigType status) implements RawAction {
   }

   private record WindowClickAction(Material cursorType) implements RawAction {
   }

   private record UseItemAction() implements RawAction {
   }

   private record FallFlyingAction(long receivedAt) implements RawAction {
   }
}
