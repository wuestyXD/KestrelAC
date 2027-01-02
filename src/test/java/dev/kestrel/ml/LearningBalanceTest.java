package dev.kestrel.ml;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LearningBalanceTest {
   @Test
   void capsLegitSessionsRelativeToCheatSessions() {
      assertTrue(LearningBalance.shouldAutoTrainLegit(0, 0));
      assertTrue(LearningBalance.shouldAutoTrainLegit(100, 0));
      assertFalse(LearningBalance.shouldAutoTrainLegit(101, 0));
      assertTrue(LearningBalance.shouldAutoTrainLegit(120, 10));
      assertFalse(LearningBalance.shouldAutoTrainLegit(121, 10));
      assertTrue(LearningBalance.shouldAutoTrainLegit(300, 100));
      assertFalse(LearningBalance.shouldAutoTrainLegit(301, 100));
   }
}
