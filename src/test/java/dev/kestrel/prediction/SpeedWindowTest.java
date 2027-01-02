package dev.kestrel.prediction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SpeedWindowTest {
   @Test
   void jitteredIntervalsAverageOut() {
      SpeedWindow window = new SpeedWindow();
      long now = 1000L;
      SpeedWindow.Result result = null;
      for (int i = 0; i < 8; i++) {
         now += i % 2 == 0 ? 38L : 62L;
         result = window.add(0.35, now);
      }

      assertNotNull(result);
      assertEquals(7.0, result.speedBps(), 0.25);
      assertTrue(result.samples() >= 4);
   }

   @Test
   void sustainedHighSpeedIsDetected() {
      SpeedWindow window = new SpeedWindow();
      long now = 1000L;
      SpeedWindow.Result result = null;
      for (int i = 0; i < 6; i++) {
         now += 50L;
         result = window.add(0.45, now);
      }

      assertNotNull(result);
      assertEquals(9.0, result.speedBps(), 0.2);
   }

   @Test
   void networkBurstResetsInsteadOfFlagging() {
      SpeedWindow window = new SpeedWindow();
      long now = 1000L;
      window.add(0.2, now);
      now += 50L;
      window.add(0.35, now);
      now += 4L;
      assertNull(window.add(0.35, now));
      SpeedWindow.Result result = null;
      for (int i = 0; i < 5; i++) {
         now += 50L;
         result = window.add(0.35, now);
      }

      assertNotNull(result);
      assertTrue(result.speedBps() < 8.0);
   }
}
