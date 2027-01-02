package dev.kestrel.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CaveOcclusionDeltaTest {
   private static final CaveOcclusionDelta.Point EYE = new CaveOcclusionDelta.Point(0.5, 65.62, 0.5);
   private static final CaveOcclusionDelta.Point CAVE = new CaveOcclusionDelta.Point(10.5, 60.5, 0.5);

   @Test
   void placingOrRemovingAWallRechecksCandidatesBehindItInBothDirections() {
      CaveOcclusionDelta.BlockPoint wall = new CaveOcclusionDelta.BlockPoint(5, 63, 0);
      assertTrue(CaveOcclusionDelta.touches(List.of(wall), EYE, CAVE));
   }

   @Test
   void unrelatedBlockChangesDoNotRecheckDistantCaveBlocks() {
      CaveOcclusionDelta.BlockPoint unrelated = new CaveOcclusionDelta.BlockPoint(5, 70, 5);
      assertFalse(CaveOcclusionDelta.touches(List.of(unrelated), EYE, CAVE));
   }

   @Test
   void limitsCandidateChunksToTheNeighbourhoodOfChangedBlocks() {
      Set<Long> aroundOrigin = CaveOcclusionDelta.chunkKeysAround(8, 8, 1);
      assertEquals(9, aroundOrigin.size());
      assertTrue(aroundOrigin.contains(chunkKey(0, 0)));
      assertTrue(aroundOrigin.contains(chunkKey(-1, -1)));
      assertTrue(aroundOrigin.contains(chunkKey(1, 1)));

      Set<Long> twoAround = CaveOcclusionDelta.chunkKeysAround(8, 8, 2);
      assertEquals(25, twoAround.size());
      assertTrue(twoAround.contains(chunkKey(-2, -2)));
      assertTrue(twoAround.contains(chunkKey(2, 2)));

      Set<Long> negative = CaveOcclusionDelta.chunkKeysAround(-1, -1, 0);
      assertEquals(Set.of(chunkKey(-1, -1)), negative);
   }

   private static long chunkKey(int x, int z) {
      return ((long)x << 32) ^ (z & 0xffffffffL);
   }
}
