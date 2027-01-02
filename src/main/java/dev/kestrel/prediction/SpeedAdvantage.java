package dev.kestrel.prediction;

/**
 * Accumulates how many extra blocks a player covers above the base speed limit, with a slow
 * decay when movement is back under the limit. This catches sustained soft speed instead of
 * requiring every single sliding window to exceed the hard tolerance.
 */
public final class SpeedAdvantage {
   private static final long MAX_STEP_MS = 1000L;
   private double advantage;
   private long lastUpdateMs;
   private boolean hasLast;

   public void reset() {
      this.advantage = 0.0;
      this.lastUpdateMs = 0L;
      this.hasLast = false;
   }

   public double add(double speedBps, double softLimitBps, long nowMs, double decayPerSecond) {
      if (!this.hasLast) {
         this.hasLast = true;
         this.lastUpdateMs = nowMs;
         return this.advantage;
      }

      long elapsed = nowMs - this.lastUpdateMs;
      if (elapsed <= 0L) {
         this.lastUpdateMs = nowMs;
         return this.advantage;
      }

      if (elapsed > MAX_STEP_MS) {
         this.reset();
         this.hasLast = true;
         this.lastUpdateMs = nowMs;
         return 0.0;
      }

      double seconds = (double)elapsed / 1000.0;
      if (speedBps > softLimitBps) {
         this.advantage += (speedBps - softLimitBps) * seconds;
      } else {
         double decay = Math.max(0.0, decayPerSecond) * seconds;
         this.advantage = Math.max(0.0, this.advantage - decay);
      }

      this.lastUpdateMs = nowMs;
      return this.advantage;
   }

   public double getAdvantage() {
      return this.advantage;
   }

   public void consume() {
      this.advantage = 0.0;
   }
}
