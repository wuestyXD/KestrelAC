package dev.kestrel.network;

import java.util.List;

/**
 * Pure helper around {@link VisibilityChange} so the anti-ESP invalidation decision can be tested
 * without a running server. Container visibility is sampled at the same box corners as
 * {@link OcclusionUtil}, so a block that only hides a corner still triggers a refresh.
 */
final class AntiEspInvalidation {
   static final double CORNER_INSET = 0.002;
   private static final double BLOCK_SPHERE_RADIUS = Math.sqrt(3.0) * 0.5 + 0.01;

   private AntiEspInvalidation() {
   }

   static boolean affectsAnyContainer(Point eye, List<Box> containers, List<BlockPoint> changedBlocks) {
      for (Box container : containers) {
         if (!couldAffectBox(eye, container, changedBlocks)) {
            continue;
         }

         if (affectsContainer(eye, container, changedBlocks)) {
            return true;
         }
      }

      return false;
   }

   private static boolean couldAffectBox(Point eye, Box box, List<BlockPoint> changedBlocks) {
      double dxBox = box.maxX() - box.minX();
      double dyBox = box.maxY() - box.minY();
      double dzBox = box.maxZ() - box.minZ();
      double boxRadius = 0.5 * Math.sqrt(dxBox * dxBox + dyBox * dyBox + dzBox * dzBox);
      double centerX = (box.minX() + box.maxX()) * 0.5;
      double centerY = (box.minY() + box.maxY()) * 0.5;
      double centerZ = (box.minZ() + box.maxZ()) * 0.5;
      double vx = centerX - eye.x();
      double vy = centerY - eye.y();
      double vz = centerZ - eye.z();
      double distanceSq = vx * vx + vy * vy + vz * vz;
      if (distanceSq <= boxRadius * boxRadius) {
         return true;
      }

      double distance = Math.sqrt(distanceSq);
      double sinTheta = Math.min(1.0, boxRadius / distance);
      double cosTheta = Math.sqrt(Math.max(0.0, 1.0 - sinTheta * sinTheta));
      double axisX = vx / distance;
      double axisY = vy / distance;
      double axisZ = vz / distance;
      for (BlockPoint block : changedBlocks) {
         if (VisibilityChange.sphereIntersectsCone(
            eye.x(), eye.y(), eye.z(),
            axisX, axisY, axisZ, cosTheta, sinTheta,
            block.x() + 0.5, block.y() + 0.5, block.z() + 0.5,
            BLOCK_SPHERE_RADIUS
         )) {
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
