package dev.kestrel.checks;

public final class CheckRules {
   private CheckRules() {
   }

   public static boolean isScaffoldSuspicious(boolean underFeet, boolean close, boolean movingFast, float pitch) {
      return underFeet && close && movingFast && pitch < -10.0F;
   }

   public static boolean isSpiderCandidate(double verticalSpeed, double horizontalSpeed, boolean climbableBlock) {
      return !climbableBlock && verticalSpeed >= 0.04 && horizontalSpeed <= 3.0;
   }

   public static long regenMinIntervalMs(long configuredMinMs, int regenerationAmplifier) {
      if (regenerationAmplifier < 0) {
         return configuredMinMs;
      }

      int ticks = Math.max(1, 50 >> Math.min(5, regenerationAmplifier));
      long expectedMs = Math.max(50L, ticks * 50L - 100L);
      return Math.min(configuredMinMs, expectedMs);
   }
}
