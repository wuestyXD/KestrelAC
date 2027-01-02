package dev.kestrel.checks.movement;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import dev.kestrel.prediction.ElytraTracker;
import dev.kestrel.utils.PotionEffects;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public class ElytraCheck extends BaseCheck {
   private final Map<UUID, ElytraTracker> trackers = new ConcurrentHashMap<>();

   public ElytraCheck(KestrelAC plugin) {
      super(plugin, "Elytra", "Movement");
   }

   public void checkMovement(Player player, PlayerData data, Location to, Location from, boolean onGround) {
      if (!this.isEnabled("elytra")) {
         return;
      }

      ElytraTracker tracker = this.trackers.computeIfAbsent(player.getUniqueId(), key -> new ElytraTracker());
      if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
         tracker.reset();
         return;
      }

      long now = System.currentTimeMillis();
      boolean gliding = player.isGliding();
      if (!gliding) {
         tracker.reset();
         return;
      }

      boolean exempt = player.isFlying()
         || player.isRiptiding()
         || player.isInsideVehicle()
         || player.isInWater()
         || player.isInLava()
         || player.isClimbing()
         || this.hasEffect(player, PotionEffects.LEVITATION)
         || this.hasEffect(player, PotionEffects.SLOW_FALLING)
         || this.isSlowBlock(data.getFeetBlock())
         || this.isSlowBlock(data.getBelowBlock())
         || this.isSlowBlock(data.getHeadBlock());
      if (exempt) {
         tracker.reset();
         return;
      }

      if (data.isTeleportGrace(now, this.plugin.getKestrelConfig().getTeleportGraceMs())
         || data.isVelocityGrace(now, this.plugin.getKestrelConfig().getVelocityGraceMs())
         || data.isAwaitingKnockback()
         || data.isExpectingKnockback()) {
         tracker.reset();
         return;
      }

      double dy = from == null ? 0.0 : to.getY() - from.getY();
      double dxz = from == null ? 0.0 : Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ());
      long cooldownMs = this.plugin.getKestrelConfig().getLong("anticheat.checks.elytra.flag-cooldown-ms", 1500L);
      double hardCap = this.plugin.getKestrelConfig().getDouble("anticheat.checks.elytra.hard-speed-cap", 12.0);
      long boostGraceMs = this.plugin.getKestrelConfig().getLong("anticheat.checks.elytra.boost-grace-ms", 4000L);
      boolean boosted = data.getLastElytraBoostMs() > 0L && now - data.getLastElytraBoostMs() <= boostGraceMs;
      if (!onGround && !boosted) {
         String cap = tracker.checkSpeedCap(dxz, now, hardCap, cooldownMs);
         if (cap != null) {
            this.flag(player, data, cap, 12);
         }
      }

      ElytraTracker.Params params = new ElytraTracker.Params(
         this.plugin.getKestrelConfig().getLong("anticheat.checks.elytra.fly-grace-ms", 1000L),
         this.plugin.getKestrelConfig().getLong("anticheat.checks.elytra.fly-window-ms", 3000L),
         this.plugin.getKestrelConfig().getInt("anticheat.checks.elytra.min-window-ticks", 30),
         this.plugin.getKestrelConfig().getDouble("anticheat.checks.elytra.max-window-dy", -0.5),
         this.plugin.getKestrelConfig().getDouble("anticheat.checks.elytra.max-window-horizontal", 1.0),
         this.plugin.getKestrelConfig().getDouble("anticheat.checks.elytra.boost-acceleration", 2.5),
         this.plugin.getKestrelConfig().getDouble("anticheat.checks.elytra.boost-speed", 10.0),
         this.plugin.getKestrelConfig().getDouble("anticheat.checks.elytra.speed-retention", 0.8),
         cooldownMs
      );
      String detail = tracker.update(dy, dxz, gliding, onGround, boosted, false, now, params);
      if (detail != null) {
         this.flag(player, data, detail, 12);
      }
   }

   public void checkFallFlying(Player player, PlayerData data, long nowMs) {
      if (!this.isEnabled("elytra")) {
         return;
      }

      if (player.getGameMode() == GameMode.CREATIVE
         || player.getGameMode() == GameMode.SPECTATOR
         || player.isFlying()
         || player.isInsideVehicle()
         || player.isInWater()
         || player.isInLava()) {
         return;
      }

      long windowMs = Math.max(500L, this.plugin.getKestrelConfig().getLong("anticheat.checks.elytra.toggle-window-ms", 2500L));
      int count = data.registerFallFlying(nowMs, windowMs);
      int required = Math.max(2, this.plugin.getKestrelConfig().getInt("anticheat.checks.elytra.toggle-count", 12));
      if (count >= required) {
         data.resetFallFlyingCount();
         this.flag(player, data, String.format("elytraToggle count=%d in %dms", count, windowMs), 12);
      }
   }

   public void removePlayer(UUID uuid) {
      this.trackers.remove(uuid);
   }

   private boolean hasEffect(Player player, org.bukkit.potion.PotionEffectType type) {
      return type != null && player.getPotionEffect(type) != null;
   }

   private boolean isSlowBlock(Material material) {
      if (material == null) {
         return false;
      }

      String name = material.name();
      return name.contains("COBWEB") || name.contains("POWDER_SNOW") || name.contains("SWEET_BERRY") || name.contains("SCAFFOLD") || name.contains("HONEY");
   }
}
