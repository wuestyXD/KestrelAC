package dev.kestrel.checks.movement;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import dev.kestrel.prediction.CollisionPredictor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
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

      BoundingBox playerBox = new BoundingBox(
         location.getX() - HALF_WIDTH, location.getY() + 0.001, location.getZ() - HALF_WIDTH,
         location.getX() + HALF_WIDTH, location.getY() + 1.801, location.getZ() + HALF_WIDTH
      );
      int minX = (int)Math.floor(location.getX() - HALF_WIDTH);
      int maxX = (int)Math.floor(location.getX() + HALF_WIDTH);
      int minY = (int)Math.floor(location.getY() + 0.001);
      int maxY = (int)Math.floor(location.getY() + 1.801);
      int minZ = (int)Math.floor(location.getZ() - HALF_WIDTH);
      int maxZ = (int)Math.floor(location.getZ() + HALF_WIDTH);
      for (int x = minX; x <= maxX; x++) {
         for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
               Block block = world.getBlockAt(x, y, z);
               Material material = block.getType();
               if (material.isAir() || this.isSoftPassable(material)) {
                  continue;
               }

               if (!playerBox.overlaps(new BoundingBox(x, y, z, x + 1, y + 1, z + 1))) {
                  continue;
               }

               if (material.isOccluding()) {
                  return material.name();
               }

               if (CollisionPredictor.overlapsShiftedAny(playerBox, block.getCollisionShape().getBoundingBoxes(), x, y, z)) {
                  return material.name();
               }
            }
         }
      }

      return null;
   }

   private boolean isSoftPassable(Material material) {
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
