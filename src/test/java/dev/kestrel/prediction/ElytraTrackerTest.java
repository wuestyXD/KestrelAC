package dev.kestrel.prediction;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ElytraTrackerTest {
   private static final ElytraTracker.Params PARAMS = new ElytraTracker.Params(
      500L, 1500L, 10, -0.25, 0.3, 2.5, 10.0, 0.8, 500L
   );

   @Test
   void hoverGlideFlagsAfterWindow() {
      ElytraTracker tracker = new ElytraTracker();
      String detail = null;
      long now = 0L;
      for (int i = 0; i < 80 && detail == null; i++) {
         now += 50L;
         detail = tracker.update(0.0, 0.005, true, false, false, false, now, PARAMS);
      }

      assertNotNull(detail);
      assertTrue(detail.contains("elytraFly"));
   }

   @Test
   void descendingGlideDoesNotFlag() {
      ElytraTracker tracker = new ElytraTracker();
      long now = 0L;
      for (int i = 0; i < 120; i++) {
         now += 50L;
         String detail = tracker.update(-0.06, 0.4, true, false, false, false, now, PARAMS);
         assertNull(detail);
      }
   }

   @Test
   void boostSpikeFlagsWithoutBoostGrace() {
      ElytraTracker tracker = new ElytraTracker();
      long now = 0L;
      String detail = null;
      for (int i = 0; i < 30 && detail == null; i++) {
         now += 50L;
         double dxz = i < 16 ? 0.45 : 3.4;
         detail = tracker.update(-0.05, dxz, true, false, false, false, now, PARAMS);
      }

      assertNotNull(detail);
      assertTrue(detail.contains("elytraBoost"));
   }

   @Test
   void boostedFlightIsExemptAndResetsWindow() {
      ElytraTracker tracker = new ElytraTracker();
      long now = 0L;
      for (int i = 0; i < 40; i++) {
         now += 50L;
         assertNull(tracker.update(0.05, 1.2, true, false, true, false, now, PARAMS));
      }

      for (int i = 0; i < 60; i++) {
         now += 50L;
         assertNull(tracker.update(-0.06, 0.4, true, false, false, false, now, PARAMS));
      }
   }

   @Test
   void hardSpeedCapFlagsEvenWithBoost() {
      ElytraTracker tracker = new ElytraTracker();
      assertNull(tracker.checkSpeedCap(4.0, 1000L, 12.0, 1000L));
      assertNotNull(tracker.checkSpeedCap(14.2, 1000L, 12.0, 1000L));
      assertNull(tracker.checkSpeedCap(14.2, 1500L, 12.0, 1000L));
      assertNotNull(tracker.checkSpeedCap(14.2, 2100L, 12.0, 1000L));
   }

   @Test
   void legitDiveClimbWithDecayingSpeedDoesNotFlag() {
      ElytraTracker tracker = new ElytraTracker();
      long now = 0L;
      double dxz = 2.0;
      for (int i = 0; i < 100; i++) {
         now += 50L;
         dxz *= 0.97;
         double dy = 0.02;
         String detail = tracker.update(dy, dxz, true, false, false, false, now, PARAMS);
         assertNull(detail);
      }
   }

   @Test
   void movingLevelGlideDoesNotFlag() {
      ElytraTracker tracker = new ElytraTracker();
      long now = 0L;
      for (int i = 0; i < 120; i++) {
         now += 50L;
         String detail = tracker.update(0.0, 0.4, true, false, false, false, now, PARAMS);
         assertNull(detail);
      }
   }
}
