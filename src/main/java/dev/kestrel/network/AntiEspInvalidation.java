package dev.kestrel.network;

import java.util.List;

/**
 * Small pure helper around {@link VisibilityChange} so the anti-ESP invalidation decision can be
 * tested without a running server.
 */
final class AntiEspInvalidation {
   static final double BLOCK_RADIUS = 1.25;

   private AntiEspInvalidation() {
   }

   static boolean affectsAnyContainer(Point eye, List<Point> containers, List<Point> changedBlocks) {
      for (Point container : containers) {
         for (Point block : changedBlocks) {
            if (VisibilityChange.blockOnSightLine(
               eye.x(), eye.y(), eye.z(),
               container.x(), container.y(), container.z(),
               block.x(), block.y(), block.z(),
               BLOCK_RADIUS
            )) {
               return true;
            }
         }
      }

      return false;
   }

   record Point(double x, double y, double z) {
   }
}
