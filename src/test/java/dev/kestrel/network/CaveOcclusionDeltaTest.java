package dev.kestrel.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class CaveOcclusionDeltaTest {
   private static final CaveOcclusionDelta.Point EYE = new CaveOcclusionDelta.Point(0.5, 65.62, 0.5);
   private static final CaveOcclusionDelta.Point CAVE = new CaveOcclusionDelta.Point(10.5, 60.5, 0.5);

   @Test
   void placingOrRemovingAWallRechecksCandidatesBehindItInBothDirections() {
      CaveOcclusionDelta.Point wall = new CaveOcclusionDelta.Point(5.5, 62.5, 0.5);
      assertTrue(CaveOcclusionDelta.touches(List.of(wall), EYE, CAVE));
   }

   @Test
   void unrelatedBlockChangesDoNotRecheckDistantCaveBlocks() {
      CaveOcclusionDelta.Point unrelated = new CaveOcclusionDelta.Point(5.5, 70.5, 5.5);
      assertFalse(CaveOcclusionDelta.touches(List.of(unrelated), EYE, CAVE));
   }
}
