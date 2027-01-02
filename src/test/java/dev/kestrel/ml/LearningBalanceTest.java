package dev.kestrel.ml;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LearningBalanceTest {
   @Test
   void capsLegitSessionsRelativeToCheatSessions() {
      assertTrue(LearningBalance.shouldAutoTrainLegit(0, 0));
      assertTrue(LearningBalance.shouldAutoTrainLegit(20, 0));
      assertFalse(LearningBalance.shouldAutoTrainLegit(21, 0));
      assertTrue(LearningBalance.shouldAutoTrainLegit(60, 20));
      assertFalse(LearningBalance.shouldAutoTrainLegit(61, 20));
   }
}
