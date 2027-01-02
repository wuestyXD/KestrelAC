package dev.kestrel.checks.movement;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.checks.CheckRules;
import dev.kestrel.data.PlayerData;
import dev.kestrel.utils.PotionEffects;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

public class SpiderCheck extends BaseCheck {
   public SpiderCheck(KestrelAC plugin) {
      super(plugin, "Spider", "Movement");
   }

   public void check(Player player, PlayerData data, Location to, boolean onGround) {
      if (!this.isEnabled("spider")) {
         return;
      }

      if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
         data.setWallTicks(0);
         return;
      }

      if (player.isFlying()
         || player.isGliding()
         || player.isRiptiding()
         || player.isClimbing()
         || player.isSwimming()
         || player.isInWater()
         || player.isInLava()
         || this.hasEffect(player, PotionEffects.LEVITATION)
         || this.hasEffect(player, PotionEffects.JUMP_BOOST)) {
         data.setWallTicks(0);
         return;
      }

      long now = System.currentTimeMillis();
      if (this.isLagging(data)
         || data.isTeleportGrace(now, this.plugin.getKestrelConfig().getTeleportGraceMs())
         || data.isVelocityGrace(now, this.plugin.getKestrelConfig().getVelocityGraceMs())
         || data.isAwaitingKnockback()
         || data.isExpectingKnockback()) {
         data.setWallTicks(0);
         return;
      }

      if (data.getVerticalSpeed() <= 0.0) {
         data.setWallTicks(0);
         return;
      }

      Material feet = data.getFeetBlock();
      Material below = data.getBelowBlock();
      if (this.isClimbable(feet) || this.isClimbable(below) || (feet != null && feet.name().contains("SCAFFOLD"))) {
         data.setWallTicks(0);
         return;
      }

      double hSpeed = data.getHorizontalSpeed();
      double velY = data.getVerticalSpeed();
      boolean climbable = this.isClimbable(feet) || this.isClimbable(below);
      if (!CheckRules.isSpiderCandidate(velY, hSpeed, climbable) || !this.isAdjacentSolid(data)) {
         data.setWallTicks(0);
         return;
      }

      int wallTicks = data.getWallTicks() + 1;
      data.setWallTicks(wallTicks);
      int minTicks = this.plugin.getKestrelConfig().getMinWallTicks();
      if (wallTicks > minTicks) {
         this.flag(player, data, String.format("wallTicks=%d vy=%.2f hSpeed=%.2f", wallTicks, velY, hSpeed), 8);
      }
   }

   private boolean hasEffect(Player player, PotionEffectType type) {
      return type != null && player.getPotionEffect(type) != null;
   }

   private boolean isClimbable(Material material) {
      if (material == null) {
         return false;
      }

      String name = material.name();
      return name.contains("LADDER") || name.contains("VINE") || name.contains("SCAFFOLDING");
   }

   private boolean isAdjacentSolid(PlayerData data) {
      Material[] blocks = new Material[]{data.getNorthBlock(), data.getSouthBlock(), data.getEastBlock(), data.getWestBlock()};
      for (Material block : blocks) {
         if (block == null) {
            continue;
         }

         String name = block.name();
         if (name.contains("SCAFFOLD")) {
            continue;
         }

         if (block.isSolid() && !name.contains("DOOR") && !name.contains("GATE") && !name.contains("FENCE")) {
            return true;
         }
      }

      return false;
   }
}
