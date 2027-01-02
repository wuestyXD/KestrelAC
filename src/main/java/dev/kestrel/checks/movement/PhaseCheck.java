package dev.kestrel.checks.movement;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

public class PhaseCheck extends BaseCheck {
   private static final double HALF_WIDTH = 0.299;

   public PhaseCheck(KestrelAC plugin) {
      super(plugin, "Phase", "Movement");
   }

   public void check(Player player, PlayerData data, Location to, boolean onGround) {
      if (!this.isEnabled("phase")) {
         return;
      }

      if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
         return;
      }

      long now = System.currentTimeMillis();
      if (this.isLagging(data)
         || player.isFlying()
         || player.isGliding()
         || player.isInsideVehicle()
         || data.isTeleportGrace(now, this.plugin.getKestrelConfig().getTeleportGraceMs())
         || data.isVelocityGrace(now, this.plugin.getKestrelConfig().getVelocityGraceMs())) {
         data.setPhaseTicks(0);
         return;
      }

      if (player.isInWater() || player.isInLava() || player.isClimbing()) {
         data.setPhaseTicks(0);
         return;
      }

      String inside = this.solidBlockInHitbox(to);
      if (inside == null) {
         data.setPhaseTicks(0);
         return;
      }

      data.setPhaseTicks(data.getPhaseTicks() + 1);
      int minTicks = this.plugin.getKestrelConfig().getMinPhaseTicks();
      if (data.getPhaseTicks() > minTicks) {
         this.flag(player, data, "inside=" + inside, 5);
         data.setPhaseTicks(0);
      }
   }

   private String solidBlockInHitbox(Location location) {
      World world = location.getWorld();
      if (world == null) {
         return null;
      }

      double[] xs = new double[]{location.getX() - HALF_WIDTH, location.getX() + HALF_WIDTH};
      double[] zs = new double[]{location.getZ() - HALF_WIDTH, location.getZ() + HALF_WIDTH};
      double[] ys = new double[]{location.getY() + 0.05, location.getY() + 1.6};
      for (double y : ys) {
         int blockY = (int)Math.floor(y);
         for (double x : xs) {
            int blockX = (int)Math.floor(x);
            for (double z : zs) {
               Material material = world.getBlockAt(blockX, blockY, (int)Math.floor(z)).getType();
               if (!this.isPassable(material)) {
                  return material.name();
               }
            }
         }
      }

      return null;
   }

   private boolean isPassable(Material material) {
      return !material.isSolid()
         || material == Material.WATER
         || material == Material.LAVA
         || material.name().contains("SLAB")
         || material.name().contains("STAIR")
         || material.name().contains("DOOR")
         || material.name().contains("GATE")
         || material.name().contains("TRAPDOOR")
         || material == Material.COBWEB
         || material == Material.SNOW
         || material.name().contains("SCAFFOLD");
   }
}
