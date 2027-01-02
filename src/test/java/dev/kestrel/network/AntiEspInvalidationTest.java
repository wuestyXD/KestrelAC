package dev.kestrel.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class AntiEspInvalidationTest {
   private static final AntiEspInvalidation.Point EYE = new AntiEspInvalidation.Point(0.5, 1.62, 0.5);
   private static final AntiEspInvalidation.Box CHEST = AntiEspInvalidation.Box.ofBlock(10, 0, 0);

   @Test
   void placingOrBreakingABlockOnTheSightLineInvalidatesTheViewer() {
      assertTrue(AntiEspInvalidation.affectsAnyContainer(
         EYE, List.of(CHEST), List.of(new AntiEspInvalidation.BlockPoint(5, 0, 0))
      ));
      assertTrue(AntiEspInvalidation.affectsAnyContainer(
         EYE, List.of(CHEST), List.of(new AntiEspInvalidation.BlockPoint(5, 1, 0))
      ));
   }

   @Test
   void cornerOnlyOcclusionOfALargeContainerStillTriggersARefresh() {
      AntiEspInvalidation.Point eye = new AntiEspInvalidation.Point(0.0, 1.2, 0.5);
      AntiEspInvalidation.Box doubleChest = new AntiEspInvalidation.Box(10, 0, 0, 12, 2, 1);
      assertTrue(AntiEspInvalidation.affectsAnyContainer(
         eye, List.of(doubleChest), List.of(new AntiEspInvalidation.BlockPoint(5, 0, 0))
      ));
   }

   @Test
   void unrelatedBuildingNearbyDoesNotTriggerAContainerRescan() {
      assertFalse(AntiEspInvalidation.affectsAnyContainer(
         EYE, List.of(CHEST), List.of(new AntiEspInvalidation.BlockPoint(5, 6, 5))
      ));
      assertFalse(AntiEspInvalidation.affectsAnyContainer(
         EYE, List.of(CHEST), List.of(new AntiEspInvalidation.BlockPoint(12, 0, 0))
      ));
   }

   @Test
   void chunkGroupsUseTheSameConservativeDecision() {
      AntiEspInvalidation.Group group = AntiEspInvalidation.Group.of(
         List.of(CHEST, AntiEspInvalidation.Box.ofBlock(11, 0, 0))
      );
      assertTrue(AntiEspInvalidation.affectsAnyGroup(
         EYE, List.of(group), List.of(new AntiEspInvalidation.BlockPoint(5, 0, 0))
      ));
      assertFalse(AntiEspInvalidation.affectsAnyGroup(
         EYE, List.of(group), List.of(new AntiEspInvalidation.BlockPoint(5, 6, 5))
      ));
   }

   @Test
   void emptyContainerSetNeedsNoInvalidation() {
      assertFalse(AntiEspInvalidation.affectsAnyContainer(
         EYE, List.of(), List.of(new AntiEspInvalidation.BlockPoint(5, 0, 0))
      ));
   }
}
