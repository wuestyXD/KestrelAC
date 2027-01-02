package dev.kestrel.checks.movement;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.checks.CheckRules;
import dev.kestrel.data.PlayerData;
import dev.kestrel.prediction.CollisionPredictor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.util.BoundingBox;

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

      if (player.isInWater()
         || player.isInLava()
         || player.isClimbing()
         || player.isSwimming()
         || player.getPose() == Pose.SWIMMING
         || player.getPose() == Pose.FALL_FLYING) {
         data.setPhaseTicks(0);
         return;
      }

      String inside = this.solidBlockInHitbox(player, to);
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

   private String solidBlockInHitbox(Player player, Location location) {
      double height = CheckRules.phaseHeight(player.getHeight(), player.isSwimming() || player.getPose() == Pose.SWIMMING);
      double halfWidth = Math.max(0.1, (player.getWidth() > 0.0 ? player.getWidth() * 0.5 : 0.3) - 0.001);
      return solidBlockInHitbox(location.getWorld(), location.getX(), location.getY(), location.getZ(), halfWidth, height);
   }

   static String solidBlockInHitbox(World world, double x, double y, double z, double halfWidth, double height) {
      if (world == null) {
         return null;
      }

      double minY = y + 0.001;
      double maxY = y + Math.max(0.2, height - 0.001);
      BoundingBox playerBox = new BoundingBox(x - halfWidth, minY, z - halfWidth, x + halfWidth, maxY, z + halfWidth);
      int minX = (int)Math.floor(playerBox.getMinX());
      int maxX = (int)Math.floor(playerBox.getMaxX());
      int minBlockY = (int)Math.floor(minY);
      int maxBlockY = (int)Math.floor(maxY);
      int minZ = (int)Math.floor(playerBox.getMinZ());
      int maxZ = (int)Math.floor(playerBox.getMaxZ());
      for (int blockX = minX; blockX <= maxX; blockX++) {
         for (int blockY = minBlockY; blockY <= maxBlockY; blockY++) {
            for (int blockZ = minZ; blockZ <= maxZ; blockZ++) {
               if (!playerBox.overlaps(new BoundingBox(blockX, blockY, blockZ, blockX + 1, blockY + 1, blockZ + 1))) {
                  continue;
               }

               Block block = world.getBlockAt(blockX, blockY, blockZ);
               Material material = block.getType();
               if (material.isAir() || isSoftPassable(material)) {
                  continue;
               }

               if (material.isOccluding()) {
                  return material.name();
               }

               if (CollisionPredictor.overlapsShiftedAny(playerBox, block.getCollisionShape().getBoundingBoxes(), blockX, blockY, blockZ)) {
                  return material.name();
               }
            }
         }
      }

      return null;
   }

   private static boolean isSoftPassable(Material material) {
      return material == Material.WATER
         || material == Material.LAVA
         || material == Material.COBWEB
         || material == Material.SNOW
         || material == Material.POWDER_SNOW
         || material == Material.SWEET_BERRY_BUSH
         || material == Material.BUBBLE_COLUMN
         || material.name().contains("SCAFFOLD");
   }

}
