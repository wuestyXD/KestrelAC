package dev.kestrel.prediction;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SpeedAdvantageTest {
   private static final double EPS = 1.0E-9;

   @Test
   void accumulatesExcessBlocksOverTime() {
      SpeedAdvantage advantage = new SpeedAdvantage();
      assertEquals(0.0, advantage.add(8.0, 7.5, 1000L, 0.1), EPS);
      assertEquals(0.1, advantage.add(8.0, 7.5, 1200L, 0.1), EPS);
      assertEquals(0.25, advantage.add(8.0, 7.5, 1500L, 0.1), EPS);
      assertEquals(0.25, advantage.getAdvantage(), EPS);
   }

   @Test
   void decaysWhenBackUnderSoftLimit() {
      SpeedAdvantage advantage = new SpeedAdvantage();
      advantage.add(8.0, 7.5, 0L, 0.1);
      assertEquals(0.5, advantage.add(8.0, 7.5, 1000L, 0.1), EPS);
      assertEquals(0.4, advantage.add(7.0, 7.5, 2000L, 0.1), EPS);
      assertEquals(0.0, advantage.add(7.0, 7.5, 6000L, 0.1), EPS);
   }

   @Test
   void resetsAfterLongGapAndConsume() {
      SpeedAdvantage advantage = new SpeedAdvantage();
      advantage.add(8.0, 7.5, 1000L, 0.1);
      advantage.add(8.0, 7.5, 1200L, 0.1);
      assertEquals(0.0, advantage.add(8.0, 7.5, 2500L, 0.1), EPS);
      advantage.add(8.0, 7.5, 2600L, 0.1);
      assertEquals(0.05, advantage.getAdvantage(), EPS);
      advantage.consume();
      assertEquals(0.0, advantage.getAdvantage(), EPS);
   }
}
