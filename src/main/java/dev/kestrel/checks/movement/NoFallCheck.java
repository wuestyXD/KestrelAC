package dev.kestrel.checks.movement;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import dev.kestrel.prediction.NoFallTracker;
import dev.kestrel.utils.PotionEffects;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class NoFallCheck extends BaseCheck implements Listener {
   private static final int MIN_FALLS = 3;
   private final Map<UUID, NoFallTracker> trackers = new ConcurrentHashMap<>();

   public NoFallCheck(KestrelAC plugin) {
      super(plugin, "NoFall", "Movement");
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
   public void onDamage(EntityDamageEvent event) {
      Entity entity = event.getEntity();
      if (!(entity instanceof Player player) || event.getCause() != EntityDamageEvent.DamageCause.FALL) {
         return;
      }

      UUID uuid = player.getUniqueId();
      boolean damaged = !event.isCancelled() && event.getFinalDamage() > 0.0;
      NoFallTracker tracker = this.trackers.computeIfAbsent(uuid, key -> new NoFallTracker());
      tracker.onFallDamage(System.currentTimeMillis(), damaged);
      if (!damaged) {
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(uuid);
      if (data != null) {
         data.registerFallDamage(true, player.getFallDistance());
      }
   }

   public void checkMovement(Player player, PlayerData data, Location to, Location from, boolean onGround) {
      if (!this.isEnabled("nofall")) {
         return;
      }

      UUID playerId = player.getUniqueId();
      NoFallTracker tracker = this.trackers.computeIfAbsent(playerId, key -> new NoFallTracker());
      if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
         data.setNoFallDistance(0.0);
         tracker.cancelPending();
         data.trimFallWindow(0);
         return;
      }

      long now = System.currentTimeMillis();
      if (data.isTeleportGrace(now, this.plugin.getKestrelConfig().getTeleportGraceMs())
         || data.isVelocityGrace(now, this.plugin.getKestrelConfig().getVelocityGraceMs())) {
         data.setNoFallDistance(0.0);
         tracker.cancelPending();
         data.trimFallWindow(0);
         return;
      }

      if (this.isLagging(data)
         || player.isInWater()
         || player.isInLava()
         || player.isGliding()
         || player.isInsideVehicle()
         || this.hasFallProtection(player, data)) {
         data.setNoFallDistance(0.0);
         tracker.cancelPending();
         data.trimFallWindow(0);
         return;
      }

      double dy = from != null ? from.getY() - to.getY() : 0.0;
      double accumulated = NoFallTracker.accumulate(data.getNoFallDistance(), dy);
      data.setNoFallDistance(accumulated);
      if (!onGround) {
         return;
      }

      double minDist = this.plugin.getKestrelConfig().getDouble("anticheat.checks.nofall.min-fall-distance", 4.0);
      if (accumulated >= minDist) {
         data.setNoFallDistance(0.0);
         NoFallTracker.Pending pending = tracker.onLanding(accumulated, now);
         if (pending != null) {
            this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> this.resolvePending(playerId, pending), 4L);
         }
      } else if (dy <= 0.01) {
         data.setNoFallDistance(0.0);
      }
   }

   private void resolvePending(UUID uuid, NoFallTracker.Pending pending) {
      NoFallTracker tracker = this.trackers.get(uuid);
      if (tracker == null) {
         return;
      }

      double distance = tracker.resolvePending(pending);
      if (distance <= 0.0) {
         return;
      }

      Player player = this.plugin.getServer().getPlayer(uuid);
      if (player == null || !player.isOnline()) {
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(uuid);
      if (data == null) {
         return;
      }

      data.registerFallDamage(false, distance);
      data.trimFallWindow(this.plugin.getKestrelConfig().getNoFallWindowFalls());
      if (data.getFallWindowSize() >= MIN_FALLS && data.getFallDamageRatio() < 0.25) {
         this.flag(player, data, String.format(Locale.ROOT, "fallRatio=%.0f%%", data.getFallDamageRatio() * 100.0), 4);
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      this.trackers.remove(event.getPlayer().getUniqueId());
   }

   private boolean hasFallProtection(Player player, PlayerData data) {
      if (PotionEffects.SLOW_FALLING != null && player.getPotionEffect(PotionEffects.SLOW_FALLING) != null) {
         return true;
      }

      if (PotionEffects.LEVITATION != null && player.getPotionEffect(PotionEffects.LEVITATION) != null) {
         return true;
      }

      Material[] materials = new Material[]{data.getFeetBlock(), data.getBelowBlock()};
      for (Material material : materials) {
         if (material == null) {
            continue;
         }

         String name = material.name();
         if (material == Material.WATER
            || material == Material.LAVA
            || material == Material.HAY_BLOCK
            || material == Material.SLIME_BLOCK
            || material == Material.HONEY_BLOCK
            || material == Material.COBWEB
            || material == Material.POWDER_SNOW
            || material == Material.SWEET_BERRY_BUSH
            || material == Material.SCAFFOLDING
            || material == Material.BUBBLE_COLUMN
            || name.contains("BED")
            || name.contains("CAULDRON")
            || name.contains("LADDER")
            || name.contains("VINE")) {
            return true;
         }
      }

      return false;
   }

}
