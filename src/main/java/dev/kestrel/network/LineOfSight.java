package dev.kestrel.network;

import java.util.Set;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

public final class LineOfSight {
   private static final Set<Material> GLASS_OR_TRANSPARENT = Set.of(
      Material.GLASS,
      Material.GLASS_PANE,
      Material.TINTED_GLASS,
      Material.WHITE_STAINED_GLASS,
      Material.ORANGE_STAINED_GLASS,
      Material.MAGENTA_STAINED_GLASS,
      Material.LIGHT_BLUE_STAINED_GLASS,
      Material.YELLOW_STAINED_GLASS,
      Material.LIME_STAINED_GLASS,
      Material.PINK_STAINED_GLASS,
      Material.GRAY_STAINED_GLASS,
      Material.LIGHT_GRAY_STAINED_GLASS,
      Material.CYAN_STAINED_GLASS,
      Material.PURPLE_STAINED_GLASS,
      Material.BLUE_STAINED_GLASS,
      Material.BROWN_STAINED_GLASS,
      Material.GREEN_STAINED_GLASS,
      Material.RED_STAINED_GLASS,
      Material.BLACK_STAINED_GLASS,
      Material.IRON_BARS,
      Material.BARRIER
   );

   private LineOfSight() {
   }

   public static boolean isBlocked(Player viewer, Location target, double maxDistance) {
      return isBlockedExcluding(viewer, target, maxDistance, null);
   }

   public static boolean isBlockedExcluding(Player viewer, Location target, double maxDistance, Location excludedBlock) {
      return !isVisiblePoint(viewer, target, maxDistance, excludedBlock, false);
   }

   public static boolean isVisiblePoint(Player viewer, Location target, double maxDistance, Location excludedBlock, boolean occludeGlass) {
      if (viewer.getWorld() == null || target == null || viewer.getWorld() != target.getWorld()) {
         return false;
      }

      Location eye = viewer.getEyeLocation();
      double distance = eye.distance(target);
      if (distance > maxDistance || distance <= 0.05) {
         return distance <= 0.05;
      }

      Vector direction = target.toVector().subtract(eye.toVector());
      RayTraceResult result = eye.getWorld().rayTraceBlocks(eye, direction, distance, FluidCollisionMode.NEVER, true);
      if (result == null || result.getHitBlock() == null) {
         return true;
      }

      if (excludedBlock != null && sameBlock(result.getHitBlock().getLocation(), excludedBlock)) {
         return true;
      }

      return !isOccludingBlock(result.getHitBlock(), occludeGlass);
   }

   private static boolean isOccludingBlock(Block block, boolean occludeGlass) {
      if (block.getBlockData().isOccluding()) {
         return true;
      }

      if (!occludeGlass) {
         return false;
      }

      return GLASS_OR_TRANSPARENT.contains(block.getType()) || block.getType().name().contains("LEAVES");
   }

   private static boolean sameBlock(Location first, Location second) {
      if (first == null || second == null || first.getWorld() == null || second.getWorld() == null) {
         return false;
      }

      if (!first.getWorld().equals(second.getWorld())) {
         return false;
      }

      return first.getBlockX() == second.getBlockX()
         && first.getBlockY() == second.getBlockY()
         && first.getBlockZ() == second.getBlockZ();
   }
}