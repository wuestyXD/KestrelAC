package dev.kestrel.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HitboxGeometryTest {
   @Test
   void distanceIsZeroInsideBox() {
      assertEquals(0.0, HitboxGeometry.distanceToBox(1.0, 2.0, 3.0, 0.0, 1.0, 2.0, 2.0, 3.0, 4.0));
   }

   @Test
   void distanceUsesClosestPointOnBox() {
      assertEquals(1.0, HitboxGeometry.distanceToBox(4.0, 1.0, 1.0, 0.0, 0.0, 0.0, 3.0, 2.0, 2.0));
      assertEquals(2.0, HitboxGeometry.distanceToBox(0.0, 4.0, 0.0, 0.0, 0.0, 0.0, 3.0, 2.0, 2.0));
   }

   @Test
   void clampClampsToRange() {
      assertEquals(2.0, HitboxGeometry.clamp(5.0, 0.0, 2.0));
      assertEquals(0.0, HitboxGeometry.clamp(-5.0, 0.0, 2.0));
      assertEquals(1.0, HitboxGeometry.clamp(1.0, 0.0, 2.0));
   }

   @Test
   void rayIntersectsRealHitbox() {
      assertTrue(HitboxGeometry.rayIntersectsBox(-1.0, 1.0, 0.0, 1.0, 0.0, 0.0, 5.0, -0.3, 0.0, -0.3, 0.3, 1.8, 0.3));
      assertTrue(HitboxGeometry.rayIntersectsBox(0.0, 1.0, 0.0, 0.0, 0.0, 1.0, 5.0, -0.3, 0.0, -0.3, 0.3, 1.8, 0.3));
   }

   @Test
   void rayMissesExpandedReachTargetWhenAimIsOffBox() {
      assertFalse(HitboxGeometry.rayIntersectsBox(-1.0, 1.0, 0.0, 1.0, 0.0, 0.0, 5.0, -0.3, 0.0, 0.8, 0.3, 1.8, 1.2));
      assertFalse(HitboxGeometry.rayIntersectsBox(-1.0, 1.0, 0.0, 1.0, 0.0, 0.0, 1.5, 2.0, 0.0, -0.3, 2.6, 1.8, 0.3));
   }
}