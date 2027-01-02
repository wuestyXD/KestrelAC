package dev.kestrel.utils;

public final class PacketValidator {
   private static final float PITCH_LIMIT = 90.01F;
   private static final double COORDINATE_LIMIT = 3.0E7;
   private static final double VERTICAL_LIMIT = 2.0E7;

   private PacketValidator() {
   }

   public static String movementViolation(double x, double y, double z, float yaw, float pitch) {
      if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
         return "non-finite movement";
      }

      if (pitch < -PITCH_LIMIT || pitch > PITCH_LIMIT) {
         return String.format("pitch=%.2f", pitch);
      }

      if (Math.abs(x) > COORDINATE_LIMIT || Math.abs(z) > COORDINATE_LIMIT || Math.abs(y) > VERTICAL_LIMIT) {
         return String.format("position=%.1f,%.1f,%.1f", x, y, z);
      }

      return null;
   }

   public static String entityIdViolation(int entityId) {
      if (entityId < 0) {
         return "entityId=" + entityId;
      }

      return null;
   }
}
