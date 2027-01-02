package dev.kestrel.checks.movement;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import dev.kestrel.prediction.CollisionPredictor;
import dev.kestrel.prediction.MovementSimulator;
import dev.kestrel.utils.PotionEffects;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public class FlightCheck extends BaseCheck {
   private static final double GRAVITY = 0.08;
   private static final double DRAG = 0.98;

   public FlightCheck(KestrelAC plugin) {
      super(plugin, "Flight", "Movement");
   }

   public void check(Player player, PlayerData data, Location to, Location from, boolean onGround) {
      if (!this.isEnabled("flight")) {
         return;
      }

      if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
         this.reset(data);
         return;
      }

      long now = System.currentTimeMillis();
      if (this.isLagging(data)
         || player.isRiptiding()
         || player.isSleeping()
         || data.isRecentlyGliding(now, 4000L)
         || MovementSimulator.isLegitimateAirState(player)
         || this.hasMovementModifier(data)) {
         this.reset(data);
         return;
      }
      long teleportGrace = this.plugin.getKestrelConfig().getTeleportGraceMs();
      long velocityGrace = this.plugin.getKestrelConfig().getVelocityGraceMs();
      if (data.isTeleportGrace(now, teleportGrace)
         || data.isVelocityGrace(now, velocityGrace)
         || data.isAwaitingKnockback()
         || data.isExpectingKnockback()) {
         this.reset(data);
         return;
      }

      long graceMs = this.plugin.getKestrelConfig().getLong("anticheat.checks.flight.join-grace-ms", 8000L);
      if (now - data.getJoinTime() < graceMs) {
         this.reset(data);
         return;
      }

      if (onGround) {
         data.setAirTicks(0);
         data.setFlightOffsetStreak(0);
         data.setLastVelY(0.0);
         data.setLastOnGround(true);
         Material belowBlock = to.clone().subtract(0.0, 0.1, 0.0).getBlock().getType();
         if (belowBlock == org.bukkit.Material.SLIME_BLOCK || belowBlock.name().contains("BED")) {
            data.markVelocity();
         }

         Material below = data.getBelowBlock();
         boolean obviousSupport = below != null && below.isOccluding();
         if (!obviousSupport && !CollisionPredictor.hasFootSupport(to) && !CollisionPredictor.hasEntityFootSupport(to, player)) {
            int spoofStreak = data.getGroundSpoofStreak() + 1;
            data.setGroundSpoofStreak(spoofStreak);
            int requiredSpoof = this.plugin.getKestrelConfig().getInt("anticheat.checks.flight.ground-spoof-streak", 3);
            if (spoofStreak >= requiredSpoof) {
               this.flag(player, data, String.format("groundSpoof=%.3f", to.getY()), 4);
               data.setGroundSpoofStreak(0);
            }
         } else {
            data.setGroundSpoofStreak(0);
         }

         return;
      }

      data.setGroundSpoofStreak(0);
      data.setLastOnGround(false);
      int air = data.getAirTicks() + 1;
      data.setAirTicks(air);

      if (from == null) {
         data.setFlightOffsetStreak(0);
         return;
      }

      double actualDY = to.getY() - from.getY();
      if (air == 1) {
         double initialVelocity = actualDY > 0.05 ? actualDY : 0.0;
         data.setLastVelY(initialVelocity);
         data.setFlightOffsetStreak(0);
         return;
      }

      double predictedDY = (data.getLastVelY() - GRAVITY) * DRAG;
      data.setLastVelY(actualDY);
      double offset = actualDY - predictedDY;
      double threshold = this.plugin.getKestrelConfig().getFlightOffsetThreshold();
      if (offset > threshold) {
         double collisionAdjusted = actualDY - CollisionPredictor.clampVerticalMove(from, predictedDY);
         if (collisionAdjusted <= threshold) {
            data.setFlightOffsetStreak(0);
            return;
         }

         offset = collisionAdjusted;
      }

      if (offset <= threshold) {
         data.setFlightOffsetStreak(0);
         return;
      }

      int streak = data.getFlightOffsetStreak() + 1;
      data.setFlightOffsetStreak(streak);
      if (streak >= this.plugin.getKestrelConfig().getFlightRequiredStreak()) {
         boolean collided = this.plugin.getKestrelConfig().isCollisionAware()
            && from != null
            && CollisionPredictor.collidesAlongPath(from, to);
         if (!collided) {
            this.flag(player, data, String.format("offset=%.3f air=%d", offset, air), 4);
         }

         data.setFlightOffsetStreak(0);
      }
   }

   private void reset(PlayerData data) {
      data.setLastOnGround(false);
      data.setLastVelY(0.0);
      data.setAirTicks(0);
      data.setFlightOffsetStreak(0);
      data.setGroundSpoofStreak(0);
   }

   private boolean hasMovementModifier(PlayerData data) {
      Material feet = data.getFeetBlock();
      Material head = data.getHeadBlock();
      Material below = data.getBelowBlock();
      if (this.isSlowMaterial(feet) || this.isSlowMaterial(head) || this.isSlowMaterial(below)) {
         return true;
      }

      return data.getNorthBlock() == Material.HONEY_BLOCK
         || data.getSouthBlock() == Material.HONEY_BLOCK
         || data.getEastBlock() == Material.HONEY_BLOCK
         || data.getWestBlock() == Material.HONEY_BLOCK;
   }

   private boolean isSlowMaterial(Material material) {
      if (material == null) {
         return false;
      }

      String name = material.name();
      return material == Material.COBWEB
         || material == Material.POWDER_SNOW
         || material == Material.SWEET_BERRY_BUSH
         || material == Material.BUBBLE_COLUMN
         || material == Material.WATER
         || material == Material.LAVA
         || name.contains("LADDER")
         || name.contains("VINE")
         || name.contains("SCAFFOLD")
         || name.contains("CAULDRON");
   }

   private double initialJumpVelocity(Player player) {
      double jumpBoost = 0.0;
      if (PotionEffects.JUMP_BOOST != null) {
         var effect = player.getPotionEffect(PotionEffects.JUMP_BOOST);
         if (effect != null) {
            jumpBoost = 0.1 * (double)(effect.getAmplifier() + 1);
         }
      }

      return 0.42 + jumpBoost;
   }
}