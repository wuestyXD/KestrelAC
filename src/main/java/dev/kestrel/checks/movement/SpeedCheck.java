package dev.kestrel.checks.movement;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import dev.kestrel.prediction.MovementSimulator;
import dev.kestrel.prediction.SpeedWindow;
import dev.kestrel.utils.PotionEffects;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public class SpeedCheck extends BaseCheck {
   private final Map<UUID, SpeedWindow> windows = new ConcurrentHashMap<>();
   private final Map<UUID, Long> lastFlagMs = new ConcurrentHashMap<>();

   public SpeedCheck(KestrelAC plugin) {
      super(plugin, "Speed", "Movement");
   }

   public void checkPosition(Player player, PlayerData data, Location to, double distance, long receivedAtMs) {
      if (!this.isEnabled("speed")) {
         return;
      }

      SpeedWindow window = this.windows.computeIfAbsent(player.getUniqueId(), key -> new SpeedWindow());
      if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
         this.reset(window, data);
         return;
      }

      long now = System.currentTimeMillis();
      if (player.isGliding() || player.isRiptiding()) {
         data.markGliding(now);
         this.reset(window, data);
         return;
      }

      if (player.isFlying()
         || player.isInsideVehicle()
         || player.isSwimming()
         || player.isInWater()
         || player.isInLava()
         || player.isClimbing()
         || this.hasEffect(player, PotionEffects.LEVITATION)
         || this.hasEffect(player, PotionEffects.SLOW_FALLING)) {
         data.markSpecialMove(now);
         this.reset(window, data);
         return;
      }

      // Elytra/riptide/in-water/vehicle momentum can exceed normal ground limits after leaving that state.
      if (now - data.getLastGlidingTimeMs() <= 4000L || now - data.getLastSpecialMoveTimeMs() <= 2500L) {
         this.reset(window, data);
         return;
      }

      if (this.isLagging(data)) {
         this.reset(window, data);
         return;
      }

      long teleportGrace = this.plugin.getKestrelConfig().getTeleportGraceMs();
      long velocityGrace = this.plugin.getKestrelConfig().getVelocityGraceMs();
      if (data.isTeleportGrace(now, teleportGrace)
         || data.isVelocityGrace(now, velocityGrace)
         || data.isAwaitingKnockback()
         || data.isExpectingKnockback()) {
         this.reset(window, data);
         return;
      }

      long graceMs = this.plugin.getKestrelConfig().getLong("anticheat.checks.flight.join-grace-ms", 8000L);
      if (now - data.getJoinTime() < graceMs) {
         this.reset(window, data);
         return;
      }

      if (player.isSprinting()) {
         data.markSprintSeen(now);
      }

      boolean sprintingRecently = now - data.getLastSprintSeenMs() <= 1500L;
      Material below = data.getBelowBlock();
      if (below == Material.SOUL_SAND || below == Material.SOUL_SOIL) {
         data.markSoulBlock(now);
      }

      double surface = MovementSimulator.getSurfaceMultiplier(below);
      if (MovementSimulator.isSlippery(below)) {
         data.markSlippery(now);
      } else if (surface < Double.MAX_VALUE / 2.0 && now - data.getLastSlipperyTimeMs() <= 2500L) {
         // Momentum from ice persists for a moment after stepping onto normal ground.
         surface = Math.max(surface, 2.0);
      }

      // Sprint speed is legal and can be held at will. The server sprint flag may lag behind or miss
      // a client sprint, so non-sneaking movement uses the sprint bound. Sneaking uses the slower
      // bound after a short transition grace from sprinting.
      boolean sneaking = player.isSneaking();
      double speedModifier = MovementSimulator.movementSpeedMultiplier(player);
      double allowedSpeed = sneaking && !sprintingRecently
         ? MovementSimulator.computeHorizontalSpeedLimit(player.getWalkSpeed(), true, false, speedModifier, surface)
         : MovementSimulator.computeHorizontalSpeedLimit(player.getWalkSpeed(), false, true, speedModifier, surface);
      if (allowedSpeed >= Double.MAX_VALUE) {
         this.reset(window, data);
         return;
      }

      int jumpBoost = this.effectAmplifier(player, PotionEffects.JUMP_BOOST);
      allowedSpeed *= MovementSimulator.jumpBoostSpeedMultiplier(jumpBoost);
      int soulSpeed = now - data.getLastSoulBlockMs() <= 6000L ? this.soulSpeedLevel(player) : 0;
      allowedSpeed *= MovementSimulator.soulSpeedMultiplier(soulSpeed);
      double pingMargin = MovementSimulator.pingTolerance(data.getPing());
      double softLimit = allowedSpeed + pingMargin;
      double tolerance = allowedSpeed * this.plugin.getKestrelConfig().getSpeedMultiplier() + pingMargin;
      SpeedWindow.Result result = window.add(distance, receivedAtMs);
      if (result == null) {
         return;
      }

      long flagCooldownMs = this.plugin.getKestrelConfig().getLong("anticheat.checks.speed.flag-cooldown-ms", 150L);
      Long lastFlag = this.lastFlagMs.get(player.getUniqueId());
      boolean cooldownFree = lastFlag == null || now - lastFlag >= flagCooldownMs;
      if (result.speedBps() > tolerance) {
         int streak = data.getSpeedStreak() + 1;
         data.setSpeedStreak(streak);
         int required = this.plugin.getKestrelConfig().getInt("anticheat.checks.speed.required-streak", 2);
         if (streak >= required && cooldownFree) {
            this.flag(player, data, String.format(
               Locale.ROOT,
               "speed=%.2f allowed=%.2f samples=%d window=%dms",
               result.speedBps(), tolerance, result.samples(), result.spanMs()
            ), 8);
            data.setSpeedStreak(0);
            window.consumeAdvantage();
            this.lastFlagMs.put(player.getUniqueId(), now);
         }
      } else {
         data.setSpeedStreak(0);
         double advantageThreshold = this.plugin.getKestrelConfig().getSpeedAdvantageBlocks();
         if (advantageThreshold > 0.0) {
            double advantage = window.addAdvantage(
               result.speedBps(), softLimit, receivedAtMs, this.plugin.getKestrelConfig().getSpeedAdvantageDecay()
            );
            if (advantage >= advantageThreshold && cooldownFree) {
               this.flag(player, data, String.format(
                  Locale.ROOT,
                  "softSpeed advantage=%.2f blocks (max=%.2f) speed=%.2f soft=%.2f hard=%.2f",
                  advantage, advantageThreshold, result.speedBps(), softLimit, tolerance
               ), 6);
               window.consumeAdvantage();
               this.lastFlagMs.put(player.getUniqueId(), now);
            }
         }
      }
   }

   private void reset(SpeedWindow window, PlayerData data) {
      window.reset();
      data.setSpeedStreak(0);
   }

   public void removePlayer(UUID uuid) {
      this.windows.remove(uuid);
      this.lastFlagMs.remove(uuid);
   }

   private boolean hasEffect(Player player, org.bukkit.potion.PotionEffectType type) {
      return type != null && player.getPotionEffect(type) != null;
   }

   private int effectAmplifier(Player player, org.bukkit.potion.PotionEffectType type) {
      if (type == null) {
         return -1;
      }

      var effect = player.getPotionEffect(type);
      return effect == null ? -1 : effect.getAmplifier();
   }

   private int soulSpeedLevel(Player player) {
      ItemStack boots = player.getInventory().getBoots();
      if (boots == null || boots.getType().isAir()) {
         return 0;
      }

      ItemMeta meta = boots.getItemMeta();
      return meta == null ? 0 : meta.getEnchantLevel(Enchantment.SOUL_SPEED);
   }
}