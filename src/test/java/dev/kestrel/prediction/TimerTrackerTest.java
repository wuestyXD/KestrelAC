package dev.kestrel.prediction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TimerTrackerTest {
   @Test
   void normalFiftyMsIntervalsDoNotFlag() {
      TimerTracker tracker = new TimerTracker(10);
      long now = 0L;
      for (int i = 0; i < 100; i++) {
         now += 50L;
         TimerTracker.Result result = tracker.add(50L, now, 0.10, 5, 1000L);
         if (result != null) {
            assertFalse(result.violation());
         }
      }
   }

   @Test
   void fastTimerFlagsAfterWindowAndStreakWithCooldown() {
      TimerTracker tracker = new TimerTracker(10);
      long now = 0L;
      TimerTracker.Result result = null;
      for (int i = 0; i < 30 && (result == null || !result.violation()); i++) {
         now += 40L;
         result = tracker.add(40L, now, 0.10, 5, 1000L);
      }

      assertNotNull(result);
      assertTrue(result.violation());
      assertEquals(40.0, result.averageMs(), 0.01);
   }

   @Test
   void jitteredButNormalAverageDoesNotFlag() {
      TimerTracker tracker = new TimerTracker(10);
      long now = 0L;
      for (int i = 0; i < 80; i++) {
         now += 50L;
         long interval = i % 2 == 0 ? 44L : 56L;
         TimerTracker.Result result = tracker.add(interval, now, 0.10, 5, 1000L);
         if (result != null) {
            assertFalse(result.violation());
         }
      }
   }

   @Test
   void hugeLagIntervalResetsWindow() {
      TimerTracker tracker = new TimerTracker(5);
      long now = 0L;
      for (int i = 0; i < 5; i++) {
         now += 40L;
         tracker.add(40L, now, 0.10, 5, 1000L);
      }

      assertNull(tracker.add(900L, now + 900L, 0.10, 5, 1000L));
      now += 900L;
      for (int i = 0; i < 4; i++) {
         now += 50L;
         assertNull(tracker.add(50L, now, 0.10, 5, 1000L));
      }
   }
}
