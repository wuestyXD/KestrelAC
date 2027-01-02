package dev.kestrel.checks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CheckRulesTest {
   @Test
   void scaffoldFlagsImpossibleLookDirectionForFastUnderfootPlacement() {
      assertFalse(CheckRules.isScaffoldSuspicious(true, true, true, 20.0, 45.0));
      assertFalse(CheckRules.isScaffoldSuspicious(true, true, true, 44.9, 45.0));
      assertTrue(CheckRules.isScaffoldSuspicious(true, true, true, 60.0, 45.0));
      assertFalse(CheckRules.isScaffoldSuspicious(false, true, true, 80.0, 45.0));
      assertFalse(CheckRules.isScaffoldSuspicious(true, true, false, 80.0, 45.0));
   }

   @Test
   void spiderIgnoresLaddersSprintJumpsAndFalling() {
      assertTrue(CheckRules.isSpiderCandidate(0.12, 1.5, false));
      assertFalse(CheckRules.isSpiderCandidate(0.12, 1.5, true));
      assertFalse(CheckRules.isSpiderCandidate(0.2, 5.0, false));
      assertFalse(CheckRules.isSpiderCandidate(-0.1, 1.5, false));
   }

   @Test
   void regenIntervalFollowsEffectAmplifier() {
      assertEquals(350L, CheckRules.regenMinIntervalMs(350L, -1));
      assertEquals(350L, CheckRules.regenMinIntervalMs(350L, 0));
      assertEquals(350L, CheckRules.regenMinIntervalMs(350L, 2));
      assertEquals(200L, CheckRules.regenMinIntervalMs(350L, 3));
      assertEquals(50L, CheckRules.regenMinIntervalMs(350L, 4));
      assertEquals(50L, CheckRules.regenMinIntervalMs(350L, 10));
   }

   @Test
   void phaseHeightUsesPoseAndFallsBackToStanding() {
      assertEquals(0.6, CheckRules.phaseHeight(1.8, true), 1.0E-9);
      assertEquals(1.5, CheckRules.phaseHeight(1.5, false), 1.0E-9);
      assertEquals(1.8, CheckRules.phaseHeight(0.0, false), 1.0E-9);
      assertEquals(1.8, CheckRules.phaseHeight(Double.NaN, false), 1.0E-9);
   }
}
