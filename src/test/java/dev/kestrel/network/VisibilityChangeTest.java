package dev.kestrel.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VisibilityChangeTest {
   @Test
   void detectsBlocksOnTheSightLineBetweenEyeAndContainer() {
      assertTrue(VisibilityChange.blockOnSightLine(0.5, 1.62, 0.5, 10.5, 0.5, 0.5, 5.5, 0.5, 0.5, 1.0));
      assertTrue(VisibilityChange.blockOnSightLine(0.5, 1.62, 0.5, 10.5, 0.5, 0.5, 5.5, 1.2, 0.5, 1.0));
      assertFalse(VisibilityChange.blockOnSightLine(0.5, 1.62, 0.5, 10.5, 0.5, 0.5, 5.5, 3.5, 0.5, 1.0));
      assertFalse(VisibilityChange.blockOnSightLine(0.5, 1.62, 0.5, 10.5, 0.5, 0.5, 12.5, 0.5, 0.5, 1.0));
      assertFalse(VisibilityChange.blockOnSightLine(0.5, 1.62, 0.5, 10.5, 0.5, 0.5, -1.5, 0.6, 0.5, 1.0));
   }

   @Test
   void ignoresZeroLengthSightLine() {
      assertFalse(VisibilityChange.blockOnSightLine(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 2.0));
   }
}
