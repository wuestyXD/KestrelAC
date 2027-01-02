package dev.kestrel.network;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/**
 * Hides armor and held items of players that are occluded behind blocks, while keeping the player
 * entity and its nametag visible (Minecraft convention). Equipment is restored predictively when
 * the target is about to step out of cover.
 */
public final class WallVisibilityManager implements Listener {
   private static final EquipmentSlot[] EQUIPMENT_SLOTS = new EquipmentSlot[]{
      EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
   };
   private final KestrelAC plugin;
   private final Map<UUID, Set<UUID>> hidden = new ConcurrentHashMap<>();
   private final Map<UUID, Map<UUID, Integer>> hiddenSignatures = new ConcurrentHashMap<>();
   private final Map<UUID, Long> lastMoveCheck = new ConcurrentHashMap<>();
   private final AtomicBoolean updateQueued = new AtomicBoolean();
   private BukkitTask task;

   public WallVisibilityManager(KestrelAC plugin) {
      this.plugin = plugin;
   }

   public void start() {
      Bukkit.getPluginManager().registerEvents(this, this.plugin);
      long interval = Math.max(1, this.plugin.getKestrelConfig().getWallVisibilityIntervalTicks());
      this.task = Bukkit.getScheduler().runTaskTimer(this.plugin, this::updateAll, 0L, interval);
      this.updateAll();
   }

   public void stop() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }

      this.restoreAll();
   }

   private void restoreAll() {
      for (Map.Entry<UUID, Set<UUID>> entry : new ArrayList<>(this.hidden.entrySet())) {
         Player viewer = Bukkit.getPlayer(entry.getKey());
         if (viewer != null) {
            for (UUID targetId : new ArrayList<>(entry.getValue())) {
               Player target = Bukkit.getPlayer(targetId);
               if (target != null && target.isOnline()) {
                  this.sendEquipment(viewer, target, this.equipmentOf(target));
               }
            }
         }
      }

      this.hidden.clear();
      this.hiddenSignatures.clear();
      this.lastMoveCheck.clear();
   }

   private void hide(Player viewer, Player target) {
      Set<UUID> targets = this.hidden.computeIfAbsent(viewer.getUniqueId(), key -> ConcurrentHashMap.newKeySet());
      if (targets.add(target.getUniqueId())) {
         this.sendEquipment(viewer, target, this.emptyEquipment());
         this.hiddenSignatures
            .computeIfAbsent(viewer.getUniqueId(), key -> new HashMap<>())
            .put(target.getUniqueId(), this.equipmentSignature(target));
      }
   }

   private void show(Player viewer, Player target) {
      Set<UUID> targets = this.hidden.get(viewer.getUniqueId());
      if (targets != null && targets.remove(target.getUniqueId())) {
         this.sendEquipment(viewer, target, this.equipmentOf(target));
      }

      Map<UUID, Integer> signatures = this.hiddenSignatures.get(viewer.getUniqueId());
      if (signatures != null) {
         signatures.remove(target.getUniqueId());
      }
   }

   private void sendEquipment(Player viewer, Player target, Map<EquipmentSlot, ItemStack> equipment) {
      try {
         viewer.sendEquipmentChange(target, equipment);
      } catch (Throwable ignored) {
      }
   }

   private Map<EquipmentSlot, ItemStack> emptyEquipment() {
      Map<EquipmentSlot, ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);
      for (EquipmentSlot slot : EQUIPMENT_SLOTS) {
         equipment.put(slot, new ItemStack(Material.AIR));
      }

      return equipment;
   }

   private Map<EquipmentSlot, ItemStack> equipmentOf(Player target) {
      Map<EquipmentSlot, ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);
      equipment.put(EquipmentSlot.HAND, target.getInventory().getItemInMainHand());
      equipment.put(EquipmentSlot.OFF_HAND, target.getInventory().getItemInOffHand());
      equipment.put(EquipmentSlot.HEAD, target.getInventory().getHelmet() == null ? new ItemStack(Material.AIR) : target.getInventory().getHelmet());
      equipment.put(EquipmentSlot.CHEST, target.getInventory().getChestplate() == null ? new ItemStack(Material.AIR) : target.getInventory().getChestplate());
      equipment.put(EquipmentSlot.LEGS, target.getInventory().getLeggings() == null ? new ItemStack(Material.AIR) : target.getInventory().getLeggings());
      equipment.put(EquipmentSlot.FEET, target.getInventory().getBoots() == null ? new ItemStack(Material.AIR) : target.getInventory().getBoots());
      return equipment;
   }

   private int equipmentSignature(Player target) {
      int hash = 1;
      for (EquipmentSlot slot : EQUIPMENT_SLOTS) {
         ItemStack item = switch (slot) {
            case HAND -> target.getInventory().getItemInMainHand();
            case OFF_HAND -> target.getInventory().getItemInOffHand();
            case HEAD -> target.getInventory().getHelmet();
            case CHEST -> target.getInventory().getChestplate();
            case LEGS -> target.getInventory().getLeggings();
            case FEET -> target.getInventory().getBoots();
            default -> null;
         };
         hash = 31 * hash + (item == null ? 0 : item.hashCode());
      }

      return hash;
   }

   private void updateAll() {
      if (!this.plugin.getKestrelConfig().isWallVisibilityEnabled()) {
         if (!this.hidden.isEmpty()) {
            this.restoreAll();
         }

         return;
      }

      List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
      if (players.size() < 2) {
         return;
      }

      for (Player viewer : players) {
         if (!viewer.isOnline()) {
            continue;
         }

         for (Player target : players) {
            this.updatePair(viewer, target);
         }
      }
   }

   private void updatePair(Player viewer, Player target) {
      if (viewer == target || !viewer.isOnline() || !target.isOnline()) {
         this.show(viewer, target);
         return;
      }

      if (viewer.hasPermission("kestrel.bypass") || target.hasPermission("kestrel.bypass")) {
         this.show(viewer, target);
         return;
      }

      double maxDistance = this.plugin.getKestrelConfig().getWallVisibilityMaxDistance();
      boolean occludeGlass = this.plugin.getKestrelConfig().isWallVisibilityOccludeGlass();
      boolean visible = OcclusionUtil.isEntityVisible(viewer, target, maxDistance, occludeGlass);
      if (!visible) {
         visible = this.isPredictedVisible(viewer, target, maxDistance, occludeGlass);
      }

      if (visible) {
         this.show(viewer, target);
      } else {
         this.hide(viewer, target);
         Map<UUID, Integer> signatures = this.hiddenSignatures.get(viewer.getUniqueId());
         if (signatures != null) {
            int signature = this.equipmentSignature(target);
            Integer previous = signatures.put(target.getUniqueId(), signature);
            if (previous == null || previous != signature) {
               this.sendEquipment(viewer, target, this.emptyEquipment());
            }
         }
      }
   }

   private boolean isPredictedVisible(Player viewer, Player target, double maxDistance, boolean occludeGlass) {
      PlayerData data = this.plugin.getPlayerDataManager().get(target.getUniqueId());
      if (data == null) {
         return false;
      }

      List<Location> history = data.getPositionHistorySnapshot();
      if (history.isEmpty()) {
         return false;
      }

      Location current = target.getLocation();
      Location last = history.get(history.size() - 1);
      Location previous = history.size() >= 2 ? history.get(history.size() - 2) : last;
      if (last.getWorld() == null || !last.getWorld().equals(current.getWorld())) {
         return false;
      }

      double dx = last.getX() - previous.getX();
      double dy = last.getY() - previous.getY();
      double dz = last.getZ() - previous.getZ();
      if (dx * dx + dy * dy + dz * dz > 4.0) {
         return false;
      }

      Location predicted = new Location(current.getWorld(), current.getX() + dx * 1.5, current.getY() + dy * 1.5, current.getZ() + dz * 1.5);
      return OcclusionUtil.isEntityVisibleAt(viewer, predicted, target.getHeight(), maxDistance, occludeGlass);
   }

   private void updatePlayer(Player player) {
      if (!this.plugin.getKestrelConfig().isWallVisibilityEnabled()) {
         return;
      }

      if (!player.isOnline()) {
         return;
      }

      for (Player other : Bukkit.getOnlinePlayers()) {
         if (other == player) {
            continue;
         }

         this.updatePair(player, other);
         this.updatePair(other, player);
      }
   }

   private void queueFullUpdate() {
      if (this.updateQueued.compareAndSet(false, true)) {
         Bukkit.getScheduler().runTask(this.plugin, () -> {
            this.updateQueued.set(false);
            this.updateAll();
         });
      }
   }

   @EventHandler
   public void onJoin(PlayerJoinEvent event) {
      this.queueFullUpdate();
   }

   @EventHandler
   public void onRespawn(PlayerRespawnEvent event) {
      this.queueFullUpdate();
   }

   @EventHandler
   public void onTeleport(PlayerTeleportEvent event) {
      this.queueFullUpdate();
   }

   @EventHandler
   public void onMove(PlayerMoveEvent event) {
      if (!this.plugin.getKestrelConfig().isWallVisibilityEnabled()) {
         return;
      }

      Player player = event.getPlayer();
      long now = System.currentTimeMillis();
      Long previous = this.lastMoveCheck.put(player.getUniqueId(), now);
      if (previous != null && now - previous < 40L) {
         return;
      }

      this.updatePlayer(player);
   }

   @EventHandler
   public void onBlockChange(BlockBreakEvent event) {
      this.queueFullUpdate();
   }

   @EventHandler
   public void onBlockPlace(BlockPlaceEvent event) {
      this.queueFullUpdate();
   }

   @EventHandler
   public void onItemHeld(PlayerItemHeldEvent event) {
      this.queueFullUpdate();
   }

   @EventHandler
   public void onSwapHands(PlayerSwapHandItemsEvent event) {
      this.queueFullUpdate();
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      UUID uuid = event.getPlayer().getUniqueId();
      this.hidden.remove(uuid);
      this.hiddenSignatures.remove(uuid);
      this.lastMoveCheck.remove(uuid);
      for (Set<UUID> targets : this.hidden.values()) {
         targets.remove(uuid);
      }

      for (Map<UUID, Integer> signatures : this.hiddenSignatures.values()) {
         signatures.remove(uuid);
      }
   }
}
