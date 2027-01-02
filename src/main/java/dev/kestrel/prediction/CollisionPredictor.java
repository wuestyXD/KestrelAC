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

   public static boolean overlapsShiftedAny(BoundingBox playerBox, Iterable<BoundingBox> localBoxes, int blockX, int blockY, int blockZ) {
      if (playerBox == null || localBoxes == null) {
         return false;
      }

      for (BoundingBox box : localBoxes) {
         if (box != null && playerBox.overlaps(box.clone().shift(blockX, blockY, blockZ))) {
            return true;
         }
      }

      return false;
   }

   public static boolean overlapsAny(BoundingBox playerBox, Iterable<BoundingBox> boxes) {
      if (playerBox == null || boxes == null) {
         return false;
      }

      for (BoundingBox box : boxes) {
         if (box != null && playerBox.overlaps(box)) {
            return true;
         }
      }

      return false;
   }

   public static double clampVerticalMove(Location from, double dy) {
      if (from == null || from.getWorld() == null || dy == 0.0) {
         return dy;
      }

      World world = from.getWorld();
      double half = PLAYER_HALF_WIDTH;
      double x = from.getX();
      double z = from.getZ();
      double minX = floor(x - half);
      double maxX = floor(x + half);
      double minZ = floor(z - half);
      double maxZ = floor(z + half);
      double startY = dy < 0.0 ? from.getY() + dy : from.getY();
      double endY = dy < 0.0 ? from.getY() : from.getY() + PLAYER_HEIGHT + dy;
      int minY = floor(startY) - 1;
      int maxY = floor(endY) + 1;
      java.util.List<BoundingBox> boxes = new java.util.ArrayList<>();
      for (int bx = (int)minX; bx <= (int)maxX; bx++) {
         for (int bz = (int)minZ; bz <= (int)maxZ; bz++) {
            for (int by = minY; by <= maxY; by++) {
               Block block = world.getBlockAt(bx, by, bz);
               if (block.getType().isAir()) {
                  continue;
               }

               for (BoundingBox local : block.getCollisionShape().getBoundingBoxes()) {
                  boxes.add(local.clone().shift(bx, by, bz));
               }
            }
         }
      }

      return clampVertical(from.getY(), half, PLAYER_HEIGHT, x, z, dy, boxes);
   }

   public static double clampVertical(
      double feetY, double halfWidth, double height, double x, double z, double dy, Iterable<BoundingBox> boxes
   ) {
      if (dy == 0.0 || boxes == null) {
         return dy;
      }

      double allowed = dy;
      double minX = x - halfWidth;
      double maxX = x + halfWidth;
      double minZ = z - halfWidth;
      double maxZ = z + halfWidth;
      double head = feetY + height;
      for (BoundingBox box : boxes) {
         if (box == null || box.getMaxX() <= minX || box.getMinX() >= maxX || box.getMaxZ() <= minZ || box.getMinZ() >= maxZ) {
            continue;
         }

         if (dy < 0.0) {
            if (box.getMaxY() <= feetY + 0.001 && box.getMaxY() >= feetY + dy - 0.001) {
               allowed = Math.max(allowed, box.getMaxY() - feetY);
            }
         } else if (box.getMinY() >= head - 0.001 && box.getMinY() <= head + dy + 0.001) {
            allowed = Math.min(allowed, box.getMinY() - head);
         }
      }

      return allowed;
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