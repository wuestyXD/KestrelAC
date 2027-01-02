package dev.kestrel.utils;

public final class HitboxGeometry {
   private HitboxGeometry() {
   }

   public static double distanceToBox(double x, double y, double z, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
      double dx = x - clamp(x, minX, maxX);
      double dy = y - clamp(y, minY, maxY);
      double dz = z - clamp(z, minZ, maxZ);
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   public static double clamp(double value, double min, double max) {
      return value < min ? min : Math.min(value, max);
   }

   /**
    * Slab test for a ray with direction (dx, dy, dz) starting at (ox, oy, oz) against an
    * axis-aligned box. The direction does not have to be normalized; maxDistance is interpreted
    * in units of the direction vector length.
    */
   public static boolean rayIntersectsBox(
      double ox,
      double oy,
      double oz,
      double dx,
      double dy,
      double dz,
      double maxDistance,
      double minX,
      double minY,
      double minZ,
      double maxX,
      double maxY,
      double maxZ
   ) {
      if (maxDistance < 0.0) {
         return false;
      }

      double tMin = 0.0;
      double tMax = maxDistance;
      double[] origins = {ox, oy, oz};
      double[] dirs = {dx, dy, dz};
      double[] mins = {minX, minY, minZ};
      double[] maxs = {maxX, maxY, maxZ};
      for (int axis = 0; axis < 3; axis++) {
         double origin = origins[axis];
         double direction = dirs[axis];
         double min = mins[axis];
         double max = maxs[axis];
         if (Math.abs(direction) < 1.0E-9) {
            if (origin < min || origin > max) {
               return false;
            }
         } else {
            double inverse = 1.0 / direction;
            double t1 = (min - origin) * inverse;
            double t2 = (max - origin) * inverse;
            if (t1 > t2) {
               double swap = t1;
               t1 = t2;
               t2 = swap;
            }

            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
               return false;
            }
         }
      }

      return tMax >= 0.0 && tMin <= maxDistance;
   }
}