package dev.kestrel.prediction;

/**
 * Pure movement tracker for elytra flight. Detects two abuse families without relying on
 * client-side state: sustained non-descending gliding (ElytraFly-style hover/ascend) and
 * implausible speed/acceleration while gliding (ElytraBoost-style bursts).
 */
public final class ElytraTracker {
   public record Params(
      long startGraceMs,
      long flyWindowMs,
      int minWindowTicks,
      double maxWindowDy,
      double maxWindowHorizontal,
      double boostAcceleration,
      double boostSpeed,
      double speedRetention,
      long cooldownMs
   ) {
   }

   private long lastUpdateMs;
   private long glideStartMs;
   private long windowStartMs;
   private int windowTicks;
   private double windowDy;
   private double windowHorizontal;
   private double windowStartDxz;
   private double previousDxz;
   private double previousSpeed;
   private long lastBoostFlagMs;
   private long lastFlyFlagMs;
   private long lastSpeedCapFlagMs;

   public void reset() {
      this.lastUpdateMs = 0L;
      this.glideStartMs = 0L;
      this.windowStartMs = 0L;
      this.windowTicks = 0;
      this.windowDy = 0.0;
      this.windowHorizontal = 0.0;
      this.windowStartDxz = 0.0;
      this.previousDxz = 0.0;
      this.previousSpeed = 0.0;
      this.lastBoostFlagMs = 0L;
      this.lastFlyFlagMs = 0L;
   }

   public void resetAll() {
      this.reset();
      this.lastSpeedCapFlagMs = 0L;
   }

   public String checkSpeedCap(double dxz, long nowMs, double hardCap, long cooldownMs) {
      if (dxz > hardCap && nowMs - this.lastSpeedCapFlagMs >= cooldownMs) {
         this.lastSpeedCapFlagMs = nowMs;
         return String.format("elytraBoost speed=%.2f b/t (cap %.2f)", dxz, hardCap);
      }

      return null;
   }

   public String update(
      double dy, double dxz, boolean gliding, boolean onGround, boolean boosted, boolean exempt, long nowMs, Params params
   ) {
      if (!gliding || onGround || boosted || exempt) {
         this.reset();
         return null;
      }

      if (this.lastUpdateMs > 0L && (nowMs < this.lastUpdateMs || nowMs - this.lastUpdateMs > 400L)) {
         this.reset();
      }

      this.lastUpdateMs = nowMs;
      if (this.glideStartMs == 0L) {
         this.glideStartMs = nowMs;
      }

      double totalSpeed = Math.sqrt(dxz * dxz + dy * dy);
      if (nowMs - this.glideStartMs < params.startGraceMs()) {
         this.previousDxz = dxz;
         this.previousSpeed = totalSpeed;
         return null;
      }

      if (this.windowStartMs == 0L) {
         this.windowStartMs = nowMs;
         this.windowTicks = 0;
         this.windowDy = 0.0;
         this.windowHorizontal = 0.0;
         this.windowStartDxz = dxz;
         this.previousDxz = dxz;
         this.previousSpeed = totalSpeed;
         this.windowTicks = 1;
         return null;
      }

      this.windowTicks++;
      this.windowDy += dy;
      this.windowHorizontal += dxz;
      double delta = totalSpeed - this.previousSpeed;
      this.previousDxz = dxz;
      this.previousSpeed = totalSpeed;
      String violation = null;
      if (nowMs - this.lastBoostFlagMs >= params.cooldownMs()) {
         if (dxz > params.boostSpeed()) {
            this.lastBoostFlagMs = nowMs;
            violation = String.format("elytraBoost speed=%.2f b/t", dxz);
         } else if (this.windowTicks > 2 && totalSpeed > 1.5 && delta > params.boostAcceleration()) {
            this.lastBoostFlagMs = nowMs;
            violation = String.format("elytraBoost accel=%.2f b/t", delta);
         }
      }

      if (nowMs - this.windowStartMs >= params.flyWindowMs() && this.windowTicks >= params.minWindowTicks()) {
         boolean speedRetained = dxz >= this.windowStartDxz * params.speedRetention() - 0.02;
         boolean stationary = this.windowHorizontal <= params.maxWindowHorizontal();
         if (this.windowDy > params.maxWindowDy()
            && speedRetained
            && stationary
            && nowMs - this.lastFlyFlagMs >= params.cooldownMs()) {
            this.lastFlyFlagMs = nowMs;
            if (violation == null) {
               violation = String.format("elytraFly dy=%.2f over %d ticks", this.windowDy, this.windowTicks);
            }
         }

         this.windowStartMs = nowMs;
         this.windowTicks = 0;
         this.windowDy = 0.0;
         this.windowHorizontal = 0.0;
         this.windowStartDxz = dxz;
      }

      return violation;
   }
}
