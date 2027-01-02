package dev.kestrel.network;

import java.util.List;

/**
 * Selects cave candidates whose sight line passes near a changed block. The same test handles
 * blocks placed in front of a cave (now hidden) and blocks removed from an opening (now visible).
 */
final class CaveOcclusionDelta {
   private static final double BLOCK_RADIUS = 1.25;

   private CaveOcclusionDelta() {
   }

   static boolean touches(List<Point> changedBlocks, Point eye, Point candidate) {
      for (Point block : changedBlocks) {
         if (VisibilityChange.blockOnSightLine(
            eye.x(), eye.y(), eye.z(),
            candidate.x(), candidate.y(), candidate.z(),
            block.x(), block.y(), block.z(),
            BLOCK_RADIUS
         )) {
            return true;
         }
      }

      return false;
   }

   record Point(double x, double y, double z) {
   }
}
