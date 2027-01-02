package dev.kestrel.prediction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MovementSimulatorTest {
   private static final double EPS = 1.0E-9;

   @Test
   void defaultWalkAndSprintLimits() {
      assertEquals(4.752, MovementSimulator.computeHorizontalSpeedLimit(0.2, false, false, 1.0, 1.0), EPS);
      assertEquals(7.41312, MovementSimulator.computeHorizontalSpeedLimit(0.2, false, true, 1.0, 1.0), EPS);
   }

   @Test
   void sneakingAndPotionModifiers() {
      assertEquals(4.752 * 0.65, MovementSimulator.computeHorizontalSpeedLimit(0.2, true, false, 1.0, 1.0), EPS);
      assertEquals(1.2, MovementSimulator.potionSpeedModifier(0, -1), EPS);
      assertEquals(1.4, MovementSimulator.potionSpeedModifier(1, -1), EPS);
      assertEquals(0.7, MovementSimulator.potionSpeedModifier(-1, 1), EPS);
      assertEquals(1.05, MovementSimulator.potionSpeedModifier(0, 0), EPS);
      assertEquals(0.0, MovementSimulator.potionSpeedModifier(-1, 9), EPS);
      assertEquals(7.41312 * 1.2, MovementSimulator.computeHorizontalSpeedLimit(0.2, false, true, 1.2, 1.0), EPS);
   }

   @Test
   void surfacesAndClamps() {
      assertEquals(4.752 * 2.0, MovementSimulator.computeHorizontalSpeedLimit(0.2, false, false, 1.0, 2.0), EPS);
      assertTrue(MovementSimulator.computeHorizontalSpeedLimit(0.2, false, false, 1.0, Double.MAX_VALUE) >= Double.MAX_VALUE / 2.0);
      assertEquals(0.05 * 20.0 * 1.08 * 1.10, MovementSimulator.computeHorizontalSpeedLimit(0.0, false, false, 1.0, 1.0), EPS);
   }

   @Test
   void jumpBoostAndSoulSpeedRaiseLimits() {
      assertEquals(1.0, MovementSimulator.jumpBoostSpeedMultiplier(-1), 1.0E-9);
      assertEquals(1.35, MovementSimulator.jumpBoostSpeedMultiplier(0), 1.0E-9);
      assertEquals(1.0, MovementSimulator.soulSpeedMultiplier(0), 1.0E-9);
      assertEquals(2.35, MovementSimulator.soulSpeedMultiplier(3), 1.0E-9);
   }

   @Test
   void pingToleranceGrowsWithLatencyAndCaps() {
      assertEquals(0.0, MovementSimulator.pingTolerance(-1), EPS);
      assertEquals(0.0, MovementSimulator.pingTolerance(50), EPS);
      assertEquals(0.4, MovementSimulator.pingTolerance(250), EPS);
      assertEquals(0.8, MovementSimulator.pingTolerance(1000), EPS);
   }
}
