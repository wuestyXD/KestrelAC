package dev.kestrel.network;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

public final class OcclusionUtil {
   private static final double CORNER_INSET = 0.002;

   private OcclusionUtil() {
   }

   public static boolean isBlockBoxVisible(Player viewer, Location blockLocation, double maxDistance, boolean occludeGlass) {
      World world = blockLocation.getWorld();
      if (world == null) {
         return false;
      }

      Location center = blockLocation.clone().add(0.5, 0.5, 0.5);
      if (LineOfSight.isVisiblePoint(viewer, center, maxDistance, blockLocation, occludeGlass)) {
         return true;
      }

      BoundingBox box = world.getBlockAt(blockLocation).getBoundingBox();
      for (Location point : sampleBox(box, blockLocation)) {
         if (LineOfSight.isVisiblePoint(viewer, point, maxDistance, blockLocation, occludeGlass)) {
            return true;
         }
      }

      return false;
   }

   public static boolean isEntityVisible(Player viewer, Entity target, double maxDistance, boolean occludeGlass) {
      return isEntityVisibleAt(viewer, target.getLocation(), target.getHeight(), maxDistance, occludeGlass);
   }

   public static boolean isEntityVisibleAt(Player viewer, Location feet, double heightValue, double maxDistance, boolean occludeGlass) {
      Location eye = viewer.getEyeLocation();
      if (eye.getWorld() == null || feet.getWorld() == null || !eye.getWorld().equals(feet.getWorld())) {
         return false;
      }

      if (maxDistance > 0.0 && eye.distanceSquared(feet) > maxDistance * maxDistance) {
         return false;
      }

      double height = Math.max(1.8, heightValue);
      Location[] points = new Location[]{
         feet.clone().add(0.0, height * 0.5, 0.0),
         feet.clone().add(0.0, Math.min(height - 0.2, 0.9), 0.0),
         feet.clone().add(0.0, 0.15, 0.0)
      };

      for (Location point : points) {
         if (LineOfSight.isVisiblePoint(viewer, point, maxDistance > 0.0 ? maxDistance : Double.MAX_VALUE, null, occludeGlass)) {
            return true;
         }
      }

      return false;
   }

   private static List<Location> sampleBox(BoundingBox box, Location worldAnchor) {
      List<Location> points = new ArrayList<>();
      double[] xs = {box.getMinX() + CORNER_INSET, box.getMaxX() - CORNER_INSET};
      double[] ys = {box.getMinY() + CORNER_INSET, box.getMaxY() - CORNER_INSET};
      double[] zs = {box.getMinZ() + CORNER_INSET, box.getMaxZ() - CORNER_INSET};

      for (double x : xs) {
         for (double y : ys) {
            for (double z : zs) {
               points.add(new Location(worldAnchor.getWorld(), x, y, z));
            }
         }
      }

      points.add(new Location(worldAnchor.getWorld(), (xs[0] + xs[1]) / 2.0, (ys[0] + ys[1]) / 2.0, (zs[0] + zs[1]) / 2.0));
      return points;
   }
}