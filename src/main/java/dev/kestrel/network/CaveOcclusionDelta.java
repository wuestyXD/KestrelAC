package dev.kestrel.network;

import java.util.List;

/**
 * Selects cave candidates whose sight line to the block center is intersected by a changed block.
 * Chunk-level culling uses a conservative cone from the eye through the changed block sphere, so
 * far-away caves behind a nearby wall are still considered without scanning every candidate.
 */
final class CaveOcclusionDelta {
   private static final double BLOCK_RADIUS = Math.sqrt(3.0) * 0.5 + 0.01;

   private CaveOcclusionDelta() {
   }

   static boolean touches(List<BlockPoint> changedBlocks, Point eye, Point candidate) {
      for (BlockPoint block : changedBlocks) {
         if (VisibilityChange.segmentIntersectsBlock(
            eye.x(), eye.y(), eye.z(),
            candidate.x(), candidate.y(), candidate.z(),
            block.x(), block.y(), block.z()
         )) {
            return true;
         }
      }

      return false;
   }

   static boolean createsFullShadow(Point eye, BlockPoint block) {
      double dx = block.x() + 0.5 - eye.x();
      double dy = block.y() + 0.5 - eye.y();
      double dz = block.z() + 0.5 - eye.z();
      return dx * dx + dy * dy + dz * dz <= BLOCK_RADIUS * BLOCK_RADIUS;
   }

   static ShadowCone shadowCone(Point eye, BlockPoint block) {
      double dx = block.x() + 0.5 - eye.x();
      double dy = block.y() + 0.5 - eye.y();
      double dz = block.z() + 0.5 - eye.z();
      double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (distance <= BLOCK_RADIUS) {
         return null;
      }

      double sinTheta = BLOCK_RADIUS / distance;
      double cosTheta = Math.sqrt(Math.max(0.0, 1.0 - sinTheta * sinTheta));
      return new ShadowCone(dx / distance, dy / distance, dz / distance, cosTheta, sinTheta);
   }

   static boolean boxSphereInShadow(Point eye, List<ShadowCone> cones, double x, double y, double z, double radius) {
      for (ShadowCone cone : cones) {
         if (VisibilityChange.sphereIntersectsCone(
            eye.x(), eye.y(), eye.z(),
            cone.axisX(), cone.axisY(), cone.axisZ(),
            cone.cosTheta(), cone.sinTheta(),
            x, y, z, radius
         )) {
            return true;
         }
      }

      return false;
   }

   record ShadowCone(double axisX, double axisY, double axisZ, double cosTheta, double sinTheta) {
   }

   record Point(double x, double y, double z) {
   }

   record BlockPoint(int x, int y, int z) {
   }
}
