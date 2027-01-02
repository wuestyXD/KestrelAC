package dev.kestrel.network;

/**
 * Geometry helper deciding whether a changed block can affect the line of sight from a viewer's
 * eye to a container. Used to avoid full Anti-ESP rescans on unrelated building activity.
 */
final class VisibilityChange {
   private VisibilityChange() {
   }

   static boolean blockOnSightLine(
      double eyeX, double eyeY, double eyeZ,
      double targetX, double targetY, double targetZ,
      double blockX, double blockY, double blockZ,
      double radius
   ) {
      double sx = targetX - eyeX;
      double sy = targetY - eyeY;
      double sz = targetZ - eyeZ;
      double lengthSq = sx * sx + sy * sy + sz * sz;
      if (lengthSq <= 1.0E-9) {
         return false;
      }

      double px = blockX - eyeX;
      double py = blockY - eyeY;
      double pz = blockZ - eyeZ;
      double t = (px * sx + py * sy + pz * sz) / lengthSq;
      if (t < 0.0 || t > 1.0) {
         return false;
      }

      double dx = px - t * sx;
      double dy = py - t * sy;
      double dz = pz - t * sz;
      return dx * dx + dy * dy + dz * dz <= radius * radius;
   }
}
