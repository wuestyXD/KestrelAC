package dev.kestrel.checks.movement;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import dev.kestrel.utils.PotionEffects;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public class JesusCheck extends BaseCheck {
   public JesusCheck(KestrelAC plugin) {
      super(plugin, "Jesus", "Movement");
   }

   public void check(Player player, PlayerData data, Location to, boolean onGround) {
      if (!this.isEnabled("jesus")) {
         return;
      }

      if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
         data.setWaterTicks(0);
         return;
      }

      if (player.isFlying()
         || player.isGliding()
         || player.isRiptiding()
         || player.isInsideVehicle()
         || player.isSwimming()
         || this.isLagging(data)
         || (PotionEffects.LEVITATION != null && player.getPotionEffect(PotionEffects.LEVITATION) != null)
         || (PotionEffects.SLOW_FALLING != null && player.getPotionEffect(PotionEffects.SLOW_FALLING) != null)) {
         data.setWaterTicks(0);
         return;
      }

      long now = System.currentTimeMillis();
      if (data.isTeleportGrace(now, this.plugin.getKestrelConfig().getTeleportGraceMs())
         || data.isVelocityGrace(now, this.plugin.getKestrelConfig().getVelocityGraceMs())) {
         data.setWaterTicks(0);
         return;
      }

      long graceMs = this.plugin.getKestrelConfig().getLong("anticheat.checks.flight.join-grace-ms", 8000L);
      if (now - data.getJoinTime() < graceMs) {
         data.setWaterTicks(0);
         return;
      }

      Material feet = data.getFeetBlock();
      Material below = data.getBelowBlock();
      if (feet == null || below == null) {
         data.setWaterTicks(0);
         return;
      }

      boolean feetInWater = feet == Material.WATER || feet == Material.BUBBLE_COLUMN;
      boolean feetAir = feet == Material.AIR || feet == Material.CAVE_AIR || feet == Material.VOID_AIR;
      boolean waterSurface = feetInWater && (below == Material.WATER || !below.isSolid())
         || feetAir && below == Material.WATER;
      if (!waterSurface || !onGround) {
         data.setWaterTicks(0);
         return;
      }

      data.setWaterTicks(data.getWaterTicks() + 1);
      int minTicks = this.plugin.getKestrelConfig().getMinWaterTicks();
      if (data.getWaterTicks() > minTicks) {
         double verticalSpeed = data.getVerticalSpeed();
         if (Math.abs(verticalSpeed) < 0.35) {
            this.flag(player, data, String.format("waterTicks=%d vy=%.2f feet=%s below=%s", data.getWaterTicks(), verticalSpeed, feet, below), 8);
         }
      }
   }
}