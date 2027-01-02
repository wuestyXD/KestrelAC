package dev.kestrel.network;

import java.util.List;

/**
 * Pure helper around {@link VisibilityChange} so the anti-ESP invalidation decision can be tested
 * without a running server. Container visibility is sampled at the same box corners as
 * {@link OcclusionUtil}, so a block that only hides a corner still triggers a refresh.
 */
final class AntiEspInvalidation {
   static final double CORNER_INSET = 0.002;

   private AntiEspInvalidation() {
   }

   static boolean affectsAnyContainer(Point eye, List<Box> containers, List<BlockPoint> changedBlocks) {
      for (Box container : containers) {
         if (affectsContainer(eye, container, changedBlocks)) {
            return true;
         }
      }

      return false;
   }

   private static boolean affectsContainer(Point eye, Box box, List<BlockPoint> changedBlocks) {
      double minX = box.minX() + CORNER_INSET;
      double maxX = box.maxX() - CORNER_INSET;
      double minY = box.minY() + CORNER_INSET;
      double maxY = box.maxY() - CORNER_INSET;
      double minZ = box.minZ() + CORNER_INSET;
      double maxZ = box.maxZ() - CORNER_INSET;
      if (affectsPoint(eye, (minX + maxX) * 0.5, (minY + maxY) * 0.5, (minZ + maxZ) * 0.5, changedBlocks)) {
         return true;
      }

      double[] xs = new double[]{minX, maxX};
      double[] ys = new double[]{minY, maxY};
      double[] zs = new double[]{minZ, maxZ};
      for (double x : xs) {
         for (double y : ys) {
            for (double z : zs) {
               if (affectsPoint(eye, x, y, z, changedBlocks)) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private static boolean affectsPoint(Point eye, double targetX, double targetY, double targetZ, List<BlockPoint> changedBlocks) {
      for (BlockPoint block : changedBlocks) {
         if (VisibilityChange.segmentIntersectsBlock(
            eye.x(), eye.y(), eye.z(),
            targetX, targetY, targetZ,
            block.x(), block.y(), block.z()
         )) {
            return true;
         }
      }

      return false;
   }

   record Point(double x, double y, double z) {
   }

   record BlockPoint(int x, int y, int z) {
   }

   record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
      static Box ofBlock(int x, int y, int z) {
         return new Box(x, y, z, x + 1, y + 1, z + 1);
      }
   }
}
