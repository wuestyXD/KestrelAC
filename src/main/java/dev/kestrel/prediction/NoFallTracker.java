package dev.kestrel.prediction;

/**
 * Fall state helper for NoFall. Landing creates a pending fall that can be resolved as missed
 * (no damage event) or cancelled by fall damage or external damage protection.
 */
public final class NoFallTracker {
   private static final long OUTCOME_WINDOW_MS = 500L;
   private double pendingDistance;
   private int generation;
   private boolean hasOutcome;
   private long lastOutcomeMs;

   public record Pending(double distance, int generation) {
   }

   public static double accumulate(double current, double dy) {
      if (dy > 0.01) {
         return Math.max(0.0, current) + dy;
      }

      return dy < -0.05 ? 0.0 : Math.max(0.0, current);
   }

   public Pending onLanding(double distance, long nowMs) {
      if (distance <= 0.0 || (this.hasOutcome && nowMs - this.lastOutcomeMs <= OUTCOME_WINDOW_MS)) {
         return null;
      }

      this.pendingDistance = distance;
      this.generation++;
      return new Pending(distance, this.generation);
   }

   public boolean onFallDamage(long nowMs, boolean damaged) {
      this.pendingDistance = 0.0;
      this.generation++;
      this.hasOutcome = true;
      this.lastOutcomeMs = nowMs;
      return damaged;
   }

   public double resolvePending(Pending pending) {
      if (pending == null || pending.generation() != this.generation || this.pendingDistance <= 0.0) {
         return 0.0;
      }

      double distance = this.pendingDistance;
      this.pendingDistance = 0.0;
      return distance;
   }

   public void cancelPending() {
      this.pendingDistance = 0.0;
      this.generation++;
   }
}
