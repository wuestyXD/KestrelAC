package dev.kestrel.checks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CheckRulesTest {
   @Test
   void scaffoldFlagsFastUnderfootPlacementWithoutDeepDownLook() {
      assertTrue(CheckRules.isScaffoldSuspicious(true, true, true, 0.0F));
      assertTrue(CheckRules.isScaffoldSuspicious(true, true, true, 40.0F));
      assertFalse(CheckRules.isScaffoldSuspicious(true, true, true, 60.0F));
      assertFalse(CheckRules.isScaffoldSuspicious(false, true, true, 10.0F));
      assertFalse(CheckRules.isScaffoldSuspicious(true, true, false, 10.0F));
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
}
