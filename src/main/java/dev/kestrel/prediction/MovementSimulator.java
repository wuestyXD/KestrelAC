package dev.kestrel.prediction;

import dev.kestrel.data.PlayerData;
import dev.kestrel.utils.PotionEffects;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

/**
 * Analytical movement limits based on vanilla walk speeds, sprint multipliers, potions, surface
 * friction and jump boosts. This is an approximation with headroom, not a tick-accurate physics
 * engine replication.
 */
public class MovementSimulator {
   private static final double GRAVITY = 0.08;
   private static final double DRAG = 0.98;
   private static final double JUMP_POWER = 0.42;

   public static double predictVelY(Player player, PlayerData data, boolean onGround, boolean wasOnGround) {
      double velY = data.getLastVelY();
      if (onGround) {
         return 0.0;
      }

      if (hasEffect(player, PotionEffects.LEVITATION)) {
         var levitation = player.getPotionEffect(PotionEffects.LEVITATION);
         return velY + (0.05 * (double)(levitation.getAmplifier() + 1) - velY) * 0.2;
      }

      if (hasEffect(player, PotionEffects.SLOW_FALLING)) {
         return Math.max(velY - 0.01, -0.06);
      }

      if (player.isGliding()) {
         return velY;
      }

      double newVelY = (velY - GRAVITY) * DRAG;
      if (wasOnGround && !onGround && velY > 0.3) {
         newVelY = jumpVelocity(player);
      }

      return newVelY;
   }

   public static double predictMaxHorizontalSpeed(Player player, PlayerData data, Location loc) {
      return predictMaxHorizontalSpeed(player, data, data.getBelowBlock() == null ? null : data.getBelowBlock(), player.isSprinting());
   }

   public static double predictMaxHorizontalSpeed(Player player, PlayerData data, Location loc, boolean sprinting) {
      return predictMaxHorizontalSpeed(player, data, data.getBelowBlock() == null ? null : data.getBelowBlock(), sprinting);
   }

   public static double predictMaxHorizontalSpeed(Player player, PlayerData data, Material below) {
      return predictMaxHorizontalSpeed(player, data, below, player.isSprinting());
   }

   public static double predictMaxHorizontalSpeed(Player player, PlayerData data, Material below, boolean sprinting) {
      double surface = getSurfaceMultiplier(below);
      return computeHorizontalSpeedLimit(
         player.getWalkSpeed(), player.isSneaking(), sprinting, movementSpeedMultiplier(player), surface
      );
   }

   /**
    * Pure speed limit calculation in blocks per second. 1.08 accounts for acceleration/drag
    * equilibrium, 1.32 for sprint-jumping, 1.10 headroom for walking tick timing and jump arcs.
    */
   public static double computeHorizontalSpeedLimit(
      double walkSpeed, boolean sneaking, boolean sprinting, double speedModifier, double surfaceMultiplier
   ) {
      if (surfaceMultiplier >= Double.MAX_VALUE / 2.0) {
         return Double.MAX_VALUE;
      }

      double base = Math.max(0.05, walkSpeed);
      if (sneaking) {
         base *= 0.65;
      }

      if (sprinting) {
         base *= 1.3;
      }

      base *= Math.max(0.0, speedModifier);
      double ground = base * 20.0 * 1.08;
      double max = sprinting ? ground * 1.32 : ground * 1.10;
      return max * surfaceMultiplier;
   }

   public static double potionSpeedModifier(int speedAmplifier, int slownessAmplifier) {
      double modifier = 1.0;
      if (speedAmplifier >= 0) {
         modifier += 0.2 * (double)(speedAmplifier + 1);
      }

      if (slownessAmplifier >= 0) {
         modifier -= 0.15 * (double)(slownessAmplifier + 1);
      }

      return Math.max(0.0, modifier);
   }

   public static boolean isSlippery(Material material) {
      return material == Material.ICE || material == Material.PACKED_ICE || material == Material.BLUE_ICE;
   }

   /**
    * Extra blocks/s tolerance for movement timing noise on high latency connections.
    */
   public static double pingTolerance(int pingMs) {
      if (pingMs <= 50) {
         return 0.0;
      }

      return Math.min(0.8, (double)(pingMs - 50) / 1000.0 * 2.0);
   }

   public static double jumpBoostSpeedMultiplier(int amplifier) {
      if (amplifier < 0) {
         return 1.0;
      }

      return 1.0 + 0.35 * (double)(amplifier + 1);
   }

   public static double soulSpeedMultiplier(int level) {
      if (level <= 0) {
         return 1.0;
      }

      return 1.0 + 0.45 * (double)level;
   }

   public static double movementSpeedMultiplier(Player player) {
      PotionEffect speed = effect(player, PotionEffects.SPEED);
      PotionEffect slowness = effect(player, PotionEffects.SLOWNESS);
      return potionSpeedModifier(
         speed == null ? -1 : speed.getAmplifier(),
         slowness == null ? -1 : slowness.getAmplifier()
      );
   }

   public static double getBlockFriction(Material material) {
      if (material == null) {
         return 0.6;
      }

      switch (material) {
         case ICE:
         case PACKED_ICE:
            return 0.98;
         case BLUE_ICE:
            return 0.989;
         case SLIME_BLOCK:
            return 0.8;
         default:
            return 0.6;
      }
   }

   public static double getSurfaceMultiplier(Material material) {
      if (material == Material.HONEY_BLOCK || material == Material.SOUL_SAND || material == Material.SOUL_SOIL || material == Material.SLIME_BLOCK) {
         return Double.MAX_VALUE;
      }

      return getBlockFriction(material) >= 0.98 ? 2.0 : 1.0;
   }

   private static PotionEffect effect(Player player, org.bukkit.potion.PotionEffectType type) {
      return type == null ? null : player.getPotionEffect(type);
   }

   private static boolean hasEffect(Player player, org.bukkit.potion.PotionEffectType type) {
      return effect(player, type) != null;
   }

   private static double jumpVelocity(Player player) {
      double jumpBoost = 0.0;
      var effect = effect(player, PotionEffects.JUMP_BOOST);
      if (effect != null) {
         jumpBoost = 0.1 * (double)(effect.getAmplifier() + 1);
      }

      return JUMP_POWER + jumpBoost;
   }

   public static boolean isLegitimateAirState(Player player) {
      if (player.getAllowFlight() || player.isFlying()) {
         return true;
      }

      if (player.isGliding()) {
         return true;
      }

      if (player.isInsideVehicle()) {
         return true;
      }

      if (hasEffect(player, PotionEffects.LEVITATION)) {
         return true;
      }

      if (hasEffect(player, PotionEffects.SLOW_FALLING)) {
         return true;
      }

      return player.isInWater() || player.isInLava() || player.isClimbing();
   }
}