package dev.kestrel.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class CaveOcclusionDeltaTest {
   private static final CaveOcclusionDelta.Point EYE = new CaveOcclusionDelta.Point(0.5, 66.62, 0.5);

   @Test
   void placingOrRemovingAWallRechecksCandidatesBehindItInBothDirections() {
      CaveOcclusionDelta.Point cave = new CaveOcclusionDelta.Point(10.5, 60.5, 0.5);
      CaveOcclusionDelta.BlockPoint wall = new CaveOcclusionDelta.BlockPoint(5, 63, 0);
      assertTrue(CaveOcclusionDelta.touches(List.of(wall), EYE, cave));
   }

   @Test
   void unrelatedBlockChangesDoNotRecheckDistantCaveBlocks() {
      CaveOcclusionDelta.Point cave = new CaveOcclusionDelta.Point(10.5, 60.5, 0.5);
      CaveOcclusionDelta.BlockPoint unrelated = new CaveOcclusionDelta.BlockPoint(5, 70, 5);
      assertFalse(CaveOcclusionDelta.touches(List.of(unrelated), EYE, cave));
   }

   @Test
   void shadowConeCoversFarCavesBehindANearbyWallAndRejectsSidewaysChunks() {
      CaveOcclusionDelta.BlockPoint wall = new CaveOcclusionDelta.BlockPoint(2, 66, 0);
      CaveOcclusionDelta.ShadowCone cone = CaveOcclusionDelta.shadowCone(EYE, wall);
      assertNotNull(cone);
      List<CaveOcclusionDelta.ShadowCone> cones = List.of(cone);
      assertTrue(CaveOcclusionDelta.boxSphereInShadow(EYE, cones, 100.5, 65.9, 0.5, 2.0));
      assertTrue(CaveOcclusionDelta.boxSphereInShadow(EYE, cones, 100.5, 50.0, 0.5, 40.0));
      assertFalse(CaveOcclusionDelta.boxSphereInShadow(EYE, cones, 100.5, 66.5, 100.5, 1.0));
   }

   @Test
   void blockAdjacentToEyeCreatesFullShadow() {
      CaveOcclusionDelta.BlockPoint adjacent = new CaveOcclusionDelta.BlockPoint(0, 66, 0);
      assertTrue(CaveOcclusionDelta.createsFullShadow(EYE, adjacent));
      assertNull(CaveOcclusionDelta.shadowCone(EYE, adjacent));
   }
}
