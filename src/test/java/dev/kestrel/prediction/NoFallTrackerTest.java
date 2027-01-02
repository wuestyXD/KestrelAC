package dev.kestrel.prediction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NoFallTrackerTest {
   private static final double EPS = 1.0E-9;

   @Test
   void accumulatesDescentAcrossPacketsAndResetsOnJump() {
      assertEquals(0.5, NoFallTracker.accumulate(0.2, 0.3), EPS);
      assertEquals(0.2, NoFallTracker.accumulate(0.2, 0.0), EPS);
      assertEquals(0.0, NoFallTracker.accumulate(3.0, -0.2), EPS);
   }

   @Test
   void missedFallResolvesOnce() {
      NoFallTracker tracker = new NoFallTracker();
      NoFallTracker.Pending pending = tracker.onLanding(5.0, 1000L);
      assertNotNull(pending);
      assertEquals(5.0, tracker.resolvePending(pending), EPS);
      assertEquals(0.0, tracker.resolvePending(pending), EPS);
   }

   @Test
   void fallDamageAfterLandingCancelsPendingMiss() {
      NoFallTracker tracker = new NoFallTracker();
      NoFallTracker.Pending pending = tracker.onLanding(5.0, 1000L);
      assertTrue(tracker.onFallDamage(1030L, true));
      assertEquals(0.0, tracker.resolvePending(pending), EPS);
   }

   @Test
   void damageBeforeLandingSuppressesDuplicateEntry() {
      NoFallTracker tracker = new NoFallTracker();
      assertTrue(tracker.onFallDamage(1000L, true));
      assertNull(tracker.onLanding(5.0, 1100L));
      assertNotNull(tracker.onLanding(5.0, 1600L));
   }

   @Test
   void cancelledDamageCountsAsProtectionWithoutEntry() {
      NoFallTracker tracker = new NoFallTracker();
      NoFallTracker.Pending pending = tracker.onLanding(5.0, 1000L);
      tracker.onFallDamage(1020L, false);
      assertEquals(0.0, tracker.resolvePending(pending), EPS);
      NoFallTracker second = new NoFallTracker();
      second.onFallDamage(1000L, false);
      assertNull(second.onLanding(5.0, 1100L));
   }

   @Test
   void cancelPendingDropsOldLanding() {
      NoFallTracker tracker = new NoFallTracker();
      NoFallTracker.Pending pending = tracker.onLanding(5.0, 1000L);
      tracker.cancelPending();
      assertEquals(0.0, tracker.resolvePending(pending), EPS);
   }
}
