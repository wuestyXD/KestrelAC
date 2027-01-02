package dev.kestrel.punishment;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/**
 * Runs the optional fancy-ban animation and executes the punishment commands configured in
 * anticheat.punishment.commands. The plugin no longer implements its own ban or kick commands.
 */
public final class PunishmentManager {
   private final KestrelAC plugin;
   private final Random random = new Random();
   private final Map<UUID, BukkitTask> tasks = new ConcurrentHashMap<>();

   public PunishmentManager(KestrelAC plugin) {
      this.plugin = plugin;
   }

   public void shutdown() {
      for (BukkitTask task : new ArrayList<>(this.tasks.values())) {
         if (task != null) {
            task.cancel();
         }
      }

      this.tasks.clear();
   }

   public void executeCommands(Player player, String check) {
      if (player != null) {
         this.executeCommands(player.getName(), check);
      }
   }

   public void executeCommands(String playerName, String check) {
      List<String> commands = this.plugin.getKestrelConfig().getPunishCommands();
      if (commands == null || commands.isEmpty()) {
         this.plugin.getLogger().warning("[Punishment] No commands configured in anticheat.punishment.commands");
         return;
      }

      String duration = this.punishmentConfig().getString("sequence.duration", "30d");
      for (String template : commands) {
         String command = CommandFormatter.format(template, playerName, check, duration);
         if (command.isBlank()) {
            continue;
         }

         if (command.startsWith("/")) {
            command = command.substring(1);
         }

         Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
      }
   }

   public void applyPunishment(Player player, String check) {
      if (player == null) {
         return;
      }

      if (!this.punishmentConfig().getBoolean("sequence.enabled", true)) {
         this.executeCommands(player, check);
         return;
      }

      UUID uuid = player.getUniqueId();
      if (this.tasks.containsKey(uuid)) {
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(player.getUniqueId());
      boolean freezeEnabled = this.punishmentConfig().getBoolean("sequence.freeze.enabled", true);
      if (data != null && freezeEnabled) {
         data.setFrozen(true);
      }

      boolean cancelMovement = this.punishmentConfig().getBoolean("sequence.cancel-movement", true);
      float originalWalk = player.getWalkSpeed();
      float originalFly = player.getFlySpeed();
      boolean originalInvulnerable = player.isInvulnerable();
      boolean originalAllowFlight = player.getAllowFlight();
      int liftTicks = Math.max(0, this.punishmentConfig().getInt("sequence.lift-ticks", 20));
      int freezeTicks = Math.max(1, this.punishmentConfig().getInt("sequence.freeze-ticks", 30));
      double liftVelocity = this.punishmentConfig().getDouble("sequence.lift-velocity", 0.16);
      AtomicInteger tick = new AtomicInteger();
      Location startLocation = player.getLocation().clone();
      Location[] anchor = new Location[]{startLocation.clone()};

      if (cancelMovement) {
         player.setWalkSpeed(0.0F);
         player.setFlySpeed(0.0F);
      }

      if (liftTicks > 0) {
         player.setInvulnerable(true);
         player.setAllowFlight(true);
      }

      String playerName = player.getName();
      BukkitTask[] holder = new BukkitTask[1];
      holder[0] = Bukkit.getScheduler().runTaskTimer(this.plugin, () -> {
         if (!player.isOnline()) {
            holder[0].cancel();
            this.tasks.remove(uuid);
            this.executeCommands(playerName, check);
            this.cleanup(data, freezeEnabled, cancelMovement, player, originalWalk, originalFly, originalInvulnerable, originalAllowFlight);
            return;
         }

         int current = tick.getAndIncrement();
         if (current < liftTicks) {
            Location liftTarget = startLocation.clone();
            liftTarget.setY(startLocation.getY() + liftVelocity * (double)(current + 1));
            anchor[0] = liftTarget;
            player.teleport(liftTarget);
            player.setVelocity(new Vector(0.0, 0.0, 0.0));
            this.playEveryTick(player);
            return;
         }

         player.teleport(anchor[0]);
         player.setVelocity(new Vector(0.0, 0.0, 0.0));
         this.playEveryTick(player);
         if (current >= liftTicks + freezeTicks - 1) {
            holder[0].cancel();
            this.tasks.remove(uuid);
            this.playFinalTick(player);
            this.scatterInventory(player);
            this.executeCommands(player, check);
            this.cleanup(data, freezeEnabled, cancelMovement, player, originalWalk, originalFly, originalInvulnerable, originalAllowFlight);
         }
      }, 0L, 1L);
      this.tasks.put(uuid, holder[0]);
   }

   private void cleanup(
      PlayerData data,
      boolean freezeEnabled,
      boolean cancelMovement,
      Player player,
      float originalWalk,
      float originalFly,
      boolean originalInvulnerable,
      boolean originalAllowFlight
   ) {
      if (data != null && freezeEnabled) {
         data.setFrozen(false);
      }

      if (player.isOnline()) {
         if (cancelMovement) {
            player.setWalkSpeed(originalWalk);
            player.setFlySpeed(originalFly);
         }

         player.setInvulnerable(originalInvulnerable);
         player.setAllowFlight(originalAllowFlight);
      }
   }

   private void scatterInventory(Player player) {
      if (!this.punishmentConfig().getBoolean("sequence.inventory.drop", true)) {
         return;
      }

      Location location = player.getLocation().clone();
      List<ItemStack> stacks = new ArrayList<>(Arrays.asList(player.getInventory().getStorageContents()));
      if (this.punishmentConfig().getBoolean("sequence.inventory.include-armor", true)) {
         stacks.addAll(Arrays.asList(player.getInventory().getArmorContents()));
      }

      stacks.addAll(Arrays.asList(player.getInventory().getExtraContents()));
      double radius = this.punishmentConfig().getDouble("sequence.inventory.radius", 2.0);
      double velocity = this.punishmentConfig().getDouble("sequence.inventory.velocity", 0.45);

      for (ItemStack stack : stacks) {
         if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) {
            continue;
         }

         Vector direction = new Vector(
            (this.random.nextDouble() - 0.5) * 2.0,
            this.random.nextDouble() * 0.9 + 0.1,
            (this.random.nextDouble() - 0.5) * 2.0
         ).normalize().multiply(velocity);

         Location drop = location.clone().add(direction.getX() * radius, 0.4, direction.getZ() * radius);
         Item dropped = player.getWorld().dropItem(drop, stack.clone());
         dropped.setVelocity(direction);
         dropped.setPickupDelay(20);
      }

      player.getInventory().clear();
   }

   private void playEveryTick(Player player) {
      List<Location> points = player.getGameMode() == GameMode.CREATIVE || player.isFlying()
         ? List.of(player.getLocation())
         : List.of(player.getLocation(), player.getLocation().add(0.0, 1.0, 0.0));

      for (Location point : points) {
         this.spawnParticles(player.getWorld(), "sequence.every-tick.particles", point);
         this.playSounds(player, "sequence.every-tick.sounds", point);
      }
   }

   private void playFinalTick(Player player) {
      Location point = player.getLocation().add(0.0, 1.0, 0.0);
      this.spawnParticles(player.getWorld(), "sequence.final-tick.particles", point);
      this.playSounds(player, "sequence.final-tick.sounds", point);
   }

   private void spawnParticles(World world, String path, Location location) {
      if (world == null || !this.punishmentConfig().isConfigurationSection(path)) {
         return;
      }

      for (String key : this.punishmentConfig().getConfigurationSection(path).getKeys(false)) {
         try {
            Particle particle = Particle.valueOf(key.toUpperCase(Locale.ROOT));
            int count = this.punishmentConfig().getInt(path + "." + key + ".count", 1);
            double offset = this.punishmentConfig().getDouble(path + "." + key + ".offset", 0.2);
            double speed = this.punishmentConfig().getDouble(path + "." + key + ".speed", 0.0);
            world.spawnParticle(particle, location, count, offset, offset, offset, speed);
         } catch (IllegalArgumentException exception) {
            if (this.plugin.getKestrelConfig().isDebug()) {
               this.plugin.getLogger().warning("[Punishment] Unknown particle: " + key);
            }
         }
      }
   }

   private void playSounds(Player player, String path, Location location) {
      if (!this.punishmentConfig().isConfigurationSection(path)) {
         return;
      }

      for (String key : this.punishmentConfig().getConfigurationSection(path).getKeys(false)) {
         try {
            Sound sound = Sound.valueOf(key.toUpperCase(Locale.ROOT));
            float volume = (float)this.punishmentConfig().getDouble(path + "." + key + ".volume", 1.0);
            float pitch = (float)this.punishmentConfig().getDouble(path + "." + key + ".pitch", 1.0);
            player.playSound(location, sound, volume, pitch);
         } catch (IllegalArgumentException exception) {
            if (this.plugin.getKestrelConfig().isDebug()) {
               this.plugin.getLogger().warning("[Punishment] Unknown sound: " + key);
            }
         }
      }
   }

   private org.bukkit.configuration.file.FileConfiguration punishmentConfig() {
      return this.plugin.getKestrelConfig().getPunishmentsConfig();
   }
}
