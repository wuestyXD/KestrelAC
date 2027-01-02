package dev.kestrel.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VisibilityChangeTest {
   @Test
   void detectsBlocksIntersectingTheSightSegmentAndIgnoresBlocksOutsideIt() {
      assertTrue(VisibilityChange.segmentIntersectsBlock(0.5, 1.62, 0.5, 10.5, 0.5, 0.5, 5, 1, 0));
      assertTrue(VisibilityChange.segmentIntersectsBlock(0.5, 1.62, 0.5, 10.5, 0.5, 0.5, 2, 1, 0));
      assertFalse(VisibilityChange.segmentIntersectsBlock(0.5, 1.62, 0.5, 10.5, 0.5, 0.5, 5, 5, 0));
      assertFalse(VisibilityChange.segmentIntersectsBlock(0.5, 1.62, 0.5, 10.5, 0.5, 0.5, 15, 0, 0));
      assertFalse(VisibilityChange.segmentIntersectsBlock(0.5, 1.62, 0.5, 10.5, 0.5, 0.5, -2, 0, 0));
   }

   @Test
   void detectsCornerAndFaceGrazesOfTheBlockBox() {
      assertTrue(VisibilityChange.segmentIntersectsBlock(0.5, 0.5, 0.5, 3.5, 1.5, 2.5, 1, 0, 1));
      assertFalse(VisibilityChange.segmentIntersectsBlock(5.5, 5.5, 5.5, 5.5, 5.5, 5.5, 1, 1, 1));
   }
}
