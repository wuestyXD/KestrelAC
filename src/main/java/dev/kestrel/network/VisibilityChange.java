package dev.kestrel.network;

/**
 * Exact segment versus block AABB test used to decide whether a changed block can affect a sight
 * line. Over-approximating a cube by a center-to-line radius misses corner and edge hits.
 */
final class VisibilityChange {
   private static final double EPSILON = 1.0E-6;

   private VisibilityChange() {
   }

   static boolean segmentIntersectsBlock(
      double eyeX, double eyeY, double eyeZ,
      double targetX, double targetY, double targetZ,
      int blockX, int blockY, int blockZ
   ) {
      double dx = targetX - eyeX;
      double dy = targetY - eyeY;
      double dz = targetZ - eyeZ;
      double tMin = 0.0;
      double tMax = 1.0;

      if (Math.abs(dx) < 1.0E-12) {
         if (eyeX < blockX - EPSILON || eyeX > blockX + 1.0 + EPSILON) {
            return false;
         }
      } else {
         double inv = 1.0 / dx;
         double t1 = (blockX - EPSILON - eyeX) * inv;
         double t2 = (blockX + 1.0 + EPSILON - eyeX) * inv;
         if (t1 > t2) {
            double swap = t1;
            t1 = t2;
            t2 = swap;
         }

         if (t1 > tMin) {
            tMin = t1;
         }

         if (t2 < tMax) {
            tMax = t2;
         }

         if (tMin > tMax) {
            return false;
         }
      }

      if (Math.abs(dy) < 1.0E-12) {
         if (eyeY < blockY - EPSILON || eyeY > blockY + 1.0 + EPSILON) {
            return false;
         }
      } else {
         double inv = 1.0 / dy;
         double t1 = (blockY - EPSILON - eyeY) * inv;
         double t2 = (blockY + 1.0 + EPSILON - eyeY) * inv;
         if (t1 > t2) {
            double swap = t1;
            t1 = t2;
            t2 = swap;
         }

         if (t1 > tMin) {
            tMin = t1;
         }

         if (t2 < tMax) {
            tMax = t2;
         }

         if (tMin > tMax) {
            return false;
         }
      }

      if (Math.abs(dz) < 1.0E-12) {
         return eyeZ >= blockZ - EPSILON && eyeZ <= blockZ + 1.0 + EPSILON;
      }

      double inv = 1.0 / dz;
      double t1 = (blockZ - EPSILON - eyeZ) * inv;
      double t2 = (blockZ + 1.0 + EPSILON - eyeZ) * inv;
      if (t1 > t2) {
         double swap = t1;
         t1 = t2;
         t2 = swap;
      }

      if (t1 > tMin) {
         tMin = t1;
      }

      if (t2 < tMax) {
         tMax = t2;
      }

      return tMin <= tMax;
   }
}
