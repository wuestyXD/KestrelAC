package dev.kestrel.prediction;

/**
 * Sliding average of displacement over recent position packets. Using a window instead of a
 * single packet interval removes network jitter and server tick batching from the speed value.
 */
public final class SpeedWindow {
   public record Result(double speedBps, long spanMs, int samples) {
   }

   private static final int MAX_SAMPLES = 6;
   private static final long MIN_INTERVAL_MS = 25L;
   private static final long MAX_INTERVAL_MS = 220L;
   private static final long MIN_SPAN_MS = 200L;
   private static final int MIN_SAMPLES = 4;

   private final double[] distances = new double[MAX_SAMPLES];
   private final long[] intervals = new long[MAX_SAMPLES];
   private int count;
   private int index;
   private double distanceSum;
   private long intervalSum;
   private boolean hasLast;
   private long lastTimeMs;
   private final SpeedAdvantage advantage = new SpeedAdvantage();

   public void reset() {
      this.count = 0;
      this.index = 0;
      this.distanceSum = 0.0;
      this.intervalSum = 0L;
      this.hasLast = false;
      this.lastTimeMs = 0L;
      this.advantage.reset();
   }

   public double addAdvantage(double speedBps, double softLimitBps, long nowMs, double decayPerSecond) {
      return this.advantage.add(speedBps, softLimitBps, nowMs, decayPerSecond);
   }

   public double getAdvantage() {
      return this.advantage.getAdvantage();
   }

   public void consumeAdvantage() {
      this.advantage.consume();
   }

   public Result add(double distance, long nowMs) {
      if (!this.hasLast) {
         this.hasLast = true;
         this.lastTimeMs = nowMs;
         return null;
      }

      long interval = nowMs - this.lastTimeMs;
      if (interval < MIN_INTERVAL_MS || interval > MAX_INTERVAL_MS) {
         this.reset();
         this.hasLast = true;
         this.lastTimeMs = nowMs;
         return null;
      }

      if (distance > 3.0) {
         this.reset();
         this.hasLast = true;
         this.lastTimeMs = nowMs;
         return null;
      }

      this.lastTimeMs = nowMs;
      if (this.count == MAX_SAMPLES) {
         this.distanceSum -= this.distances[this.index];
         this.intervalSum -= this.intervals[this.index];
      } else {
         this.count++;
      }

      this.distances[this.index] = Math.max(0.0, distance);
      this.intervals[this.index] = interval;
      this.index = (this.index + 1) % MAX_SAMPLES;
      this.distanceSum += Math.max(0.0, distance);
      this.intervalSum += interval;
      if (this.count < MIN_SAMPLES || this.intervalSum < MIN_SPAN_MS) {
         return null;
      }

      double speed = this.distanceSum / ((double)this.intervalSum / 1000.0);
      return new Result(speed, this.intervalSum, this.count);
   }
}
