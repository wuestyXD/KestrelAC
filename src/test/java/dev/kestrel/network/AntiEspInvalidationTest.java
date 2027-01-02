package dev.kestrel.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class AntiEspInvalidationTest {
   private static final AntiEspInvalidation.Point EYE = new AntiEspInvalidation.Point(0.5, 1.62, 0.5);
   private static final AntiEspInvalidation.Point CHEST = new AntiEspInvalidation.Point(10.5, 0.5, 0.5);

   @Test
   void placingOrBreakingABlockOnTheSightLineInvalidatesTheViewer() {
      assertTrue(AntiEspInvalidation.affectsAnyContainer(
         EYE, List.of(CHEST), List.of(new AntiEspInvalidation.Point(5.5, 0.5, 0.5))
      ));
      assertTrue(AntiEspInvalidation.affectsAnyContainer(
         EYE, List.of(CHEST), List.of(new AntiEspInvalidation.Point(5.5, 1.5, 0.5))
      ));
   }

   @Test
   void unrelatedBuildingNearbyDoesNotTriggerAContainerRescan() {
      assertFalse(AntiEspInvalidation.affectsAnyContainer(
         EYE, List.of(CHEST), List.of(new AntiEspInvalidation.Point(5.5, 6.5, 6.5))
      ));
      assertFalse(AntiEspInvalidation.affectsAnyContainer(
         EYE, List.of(CHEST), List.of(new AntiEspInvalidation.Point(12.5, 0.5, 0.5))
      ));
   }

   @Test
   void emptyContainerSetNeedsNoInvalidation() {
      assertFalse(AntiEspInvalidation.affectsAnyContainer(
         EYE, List.of(), List.of(new AntiEspInvalidation.Point(5.5, 0.5, 0.5))
      ));
   }
}
