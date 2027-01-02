package dev.kestrel.prediction;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Vehicle;
import org.bukkit.util.BoundingBox;

public final class CollisionPredictor {
   private static final double PLAYER_HALF_WIDTH = 0.3;
   private static final double PLAYER_HEIGHT = 1.8;
   private static final double PATH_STEP = 0.15;

   private CollisionPredictor() {
   }

   public static boolean collides(Location location) {
      World world = location.getWorld();
      if (world == null) {
         return false;
      }

      double hx = location.getX();
      double hy = location.getY();
      double hz = location.getZ();
      int minX = floor(hx - PLAYER_HALF_WIDTH);
      int maxX = floor(hx + PLAYER_HALF_WIDTH);
      int minY = floor(hy);
      int maxY = floor(hy + PLAYER_HEIGHT);
      int minZ = floor(hz - PLAYER_HALF_WIDTH);
      int maxZ = floor(hz + PLAYER_HALF_WIDTH);

      for (int x = minX; x <= maxX; x++) {
         for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
               Block block = world.getBlockAt(x, y, z);
               BoundingBox blockBox = block.getBoundingBox();
               if (blockBox.getWidthX() > 0.0 && blockBox.getHeight() > 0.0 && blockBox.getWidthZ() > 0.0) {
                  BoundingBox playerBox = new BoundingBox(
                     hx - PLAYER_HALF_WIDTH,
                     hy,
                     hz - PLAYER_HALF_WIDTH,
                     hx + PLAYER_HALF_WIDTH,
                     hy + PLAYER_HEIGHT,
                     hz + PLAYER_HALF_WIDTH
                  );

                  if (playerBox.overlaps(blockBox)) {
                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   public static boolean hasFootSupport(Location feet) {
      if (feet == null) {
         return false;
      }

      World world = feet.getWorld();
      if (world == null) {
         return false;
      }

      double hx = feet.getX();
      double hy = feet.getY();
      double hz = feet.getZ();
      BoundingBox footBox = new BoundingBox(
         hx - PLAYER_HALF_WIDTH,
         hy - 0.12,
         hz - PLAYER_HALF_WIDTH,
         hx + PLAYER_HALF_WIDTH,
         hy + 0.02,
         hz + PLAYER_HALF_WIDTH
      );

      int minX = floor(hx - PLAYER_HALF_WIDTH);
      int maxX = floor(hx + PLAYER_HALF_WIDTH);
      // Fences, walls and closed fence gates have a 1.5 block collision shape.
      int minY = floor(hy - 1.6);
      int maxY = floor(hy + 0.02);
      int minZ = floor(hz - PLAYER_HALF_WIDTH);
      int maxZ = floor(hz + PLAYER_HALF_WIDTH);

      for (int x = minX; x <= maxX; x++) {
         for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
               Block block = world.getBlockAt(x, y, z);
               if (block.getType().isAir()) {
                  continue;
               }

               for (BoundingBox localBox : block.getCollisionShape().getBoundingBoxes()) {
                  if (localBox.clone().shift(x, y, z).overlaps(footBox)) {
                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   public static boolean hasEntityFootSupport(Location feet, Entity ignore) {
      if (feet == null || feet.getWorld() == null) {
         return false;
      }

      World world = feet.getWorld();
      double hx = feet.getX();
      double hy = feet.getY();
      double hz = feet.getZ();
      BoundingBox footBox = new BoundingBox(
         hx - PLAYER_HALF_WIDTH,
         hy - 0.15,
         hz - PLAYER_HALF_WIDTH,
         hx + PLAYER_HALF_WIDTH,
         hy + 0.02,
         hz + PLAYER_HALF_WIDTH
      );
      for (Entity entity : world.getNearbyEntities(footBox)) {
         if (entity == ignore || entity.isDead() || !entity.isValid()) {
            continue;
         }

         if (!(entity instanceof LivingEntity) && !(entity instanceof Vehicle)) {
            continue;
         }

         BoundingBox box = entity.getBoundingBox();
         if (box.getWidthX() > 0.0 && box.getHeight() > 0.0 && box.getWidthZ() > 0.0 && footBox.overlaps(box)) {
            return true;
         }
      }

      return false;
   }

   public static boolean collidesAlongPath(Location from, Location to) {
      if (from == null || to == null || from.getWorld() == null || to.getWorld() == null || !from.getWorld().equals(to.getWorld())) {
         return false;
      }

      double dx = to.getX() - from.getX();
      double dy = to.getY() - from.getY();
      double dz = to.getZ() - from.getZ();
      double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (distance <= 0.0) {
         return collides(to);
      }

      int steps = Math.max(1, (int)Math.ceil(distance / PATH_STEP));
      for (int i = 1; i <= steps; i++) {
         double t = (double)i / (double)steps;
         Location sample = new Location(
            from.getWorld(),
            from.getX() + dx * t,
            from.getY() + dy * t,
            from.getZ() + dz * t
         );

         if (collides(sample)) {
            return true;
         }
      }

      return collides(to);
   }

   private static int floor(double value) {
      return (int)Math.floor(value);
   }
}