package dev.kestrel.prediction;

import java.util.Arrays;

/**
 * Sliding-window timer analysis. Only position packets should be fed here; mouse look packets
 * must not affect the average interval.
 */
public final class TimerTracker {
   public record Result(double averageMs, double deviation, boolean violation) {
   }

   private final long[] intervals;
   private int index;
   private int count;
   private long sum;
   private int streak;
   private long lastFlagMs;

   public TimerTracker(int windowSize) {
      int size = Math.max(5, windowSize);
      this.intervals = new long[size];
      Arrays.fill(this.intervals, -1L);
   }

   public void reset() {
      Arrays.fill(this.intervals, -1L);
      this.index = 0;
      this.count = 0;
      this.sum = 0L;
      this.streak = 0;
      this.lastFlagMs = 0L;
   }

   public Result add(long intervalMs, long nowMs, double maxDeviation, int requiredStreak, long flagCooldownMs) {
      if (intervalMs <= 0L || intervalMs > 500L) {
         this.resetPartialWindow();
         return null;
      }

      if (this.count == this.intervals.length) {
         this.sum -= this.intervals[this.index];
      } else {
         this.count++;
      }

      this.intervals[this.index] = intervalMs;
      this.sum += intervalMs;
      this.index = (this.index + 1) % this.intervals.length;
      if (this.count < this.intervals.length) {
         return null;
      }

      double average = (double)this.sum / (double)this.intervals.length;
      double deviation = Math.abs(average - 50.0) / 50.0;
      if (deviation > maxDeviation && average < 50.0) {
         this.streak++;
         if (this.streak >= Math.max(1, requiredStreak) && nowMs - this.lastFlagMs >= flagCooldownMs) {
            this.streak = 0;
            this.lastFlagMs = nowMs;
            return new Result(average, deviation, true);
         }
      } else {
         this.streak = 0;
      }

      return new Result(average, deviation, false);
   }

   private void resetPartialWindow() {
      Arrays.fill(this.intervals, -1L);
      this.index = 0;
      this.count = 0;
      this.sum = 0L;
      this.streak = 0;
   }
}
