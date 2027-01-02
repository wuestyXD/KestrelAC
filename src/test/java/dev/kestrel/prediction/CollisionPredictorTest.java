package dev.kestrel.prediction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;

class CollisionPredictorTest {
   private static final double EPS = 1.0E-9;

   @Test
   void clampsFallingToBlockTop() {
      List<BoundingBox> boxes = List.of(new BoundingBox(0, 64, 0, 1, 65, 1));
      assertEquals(-1.0, CollisionPredictor.clampVertical(66.0, 0.3, 1.8, 0.5, 0.5, -5.0, boxes), EPS);
      assertEquals(-5.0, CollisionPredictor.clampVertical(66.0, 0.3, 1.8, 3.0, 3.0, -5.0, boxes), EPS);
   }

   @Test
   void clampsRisingToBlockBottom() {
      List<BoundingBox> boxes = List.of(new BoundingBox(0, 68, 0, 1, 69, 1));
      assertEquals(0.2, CollisionPredictor.clampVertical(66.0, 0.3, 1.8, 0.5, 0.5, 4.0, boxes), EPS);
      assertEquals(0.1, CollisionPredictor.clampVertical(66.0, 0.3, 1.8, 0.5, 0.5, 0.1, boxes), EPS);
   }

   @Test
   void ignoresBoxesBehindMovementDirection() {
      List<BoundingBox> floor = List.of(new BoundingBox(0, 64, 0, 1, 65, 1));
      assertEquals(2.0, CollisionPredictor.clampVertical(65.0, 0.3, 1.8, 0.5, 0.5, 2.0, floor), EPS);
      List<BoundingBox> ceiling = List.of(new BoundingBox(0, 68, 0, 1, 69, 1));
      assertEquals(-2.0, CollisionPredictor.clampVertical(66.0, 0.3, 1.8, 0.5, 0.5, -2.0, ceiling), EPS);
   }

   @Test
   void detectsOverlapWithAnyCollisionBox() {
      BoundingBox player = new BoundingBox(0.2, 64.0, 0.2, 0.8, 65.8, 0.8);
      assertTrue(CollisionPredictor.overlapsAny(player, List.of(new BoundingBox(0, 65, 0, 1, 66, 1))));
      assertFalse(CollisionPredictor.overlapsAny(player, List.of(new BoundingBox(0, 63, 0, 1, 63.9, 1))));
   }

   @Test
   void shiftsLocalBlockBoxesBeforeOverlapCheck() {
      BoundingBox player = new BoundingBox(10.2, 64.0, 10.2, 10.8, 65.8, 10.8);
      List<BoundingBox> local = List.of(new BoundingBox(0, 0, 0, 1, 1, 1));
      assertTrue(CollisionPredictor.overlapsShiftedAny(player, local, 10, 64, 10));
      assertFalse(CollisionPredictor.overlapsShiftedAny(player, local, 2, 64, 10));
   }
}
