package dev.kestrel.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AttackReachResolverTest {
   @Test
   void normalWeaponStaysAtDefaultReach() {
      AttackReachResolver.Range sword = new AttackReachResolver.Range(3.0, 0.0);
      assertEquals(3.0, sword.effectiveMax(), 1.0E-6);
      assertEquals(0.425, AttackReachResolver.computeLagBuffer(34), 1.0E-6);
      assertEquals(3.475, Math.max(3.05, sword.effectiveMax()) + AttackReachResolver.computeLagBuffer(34), 1.0E-6);
   }

   @Test
   void spearUsesItsComponentReach() {
      AttackReachResolver.Range spear = new AttackReachResolver.Range(4.5, 0.125);
      assertEquals(4.625, spear.effectiveMax(), 1.0E-6);
      assertEquals(5.05, Math.max(3.05, spear.effectiveMax()) + AttackReachResolver.computeLagBuffer(34), 1.0E-6);
   }

   @Test
   void lagBufferNeverDropsBelowLowPingFloor() {
      assertEquals(AttackReachResolver.computeLagBuffer(0), AttackReachResolver.computeLagBuffer(50), 1.0E-6);
      assertEquals(0.425, AttackReachResolver.computeLagBuffer(50), 1.0E-6);
      assertEquals(0.8, AttackReachResolver.computeLagBuffer(100), 1.0E-6);
   }

   @Test
   void resolvesSwordSpearCreativeAndFallbackRanges() {
      assertEquals(3.0, AttackReachResolver.resolveRange(false, 3.0, 6.5, 0.0, 4.0).effectiveMax(), 1.0E-6);
      assertEquals(4.625, AttackReachResolver.resolveRange(false, 4.5, 6.5, 0.125, 4.0).effectiveMax(), 1.0E-6);
      assertEquals(6.5, AttackReachResolver.resolveRange(true, 3.0, 6.5, 0.0, 4.0).effectiveMax(), 1.0E-6);
      assertEquals(4.0, AttackReachResolver.resolveRange(false, 0.0, 0.0, 0.0, 4.0).effectiveMax(), 1.0E-6);
      assertEquals(5.0, AttackReachResolver.resolveRange(true, 0.0, 0.0, 0.0, 4.0).effectiveMax(), 1.0E-6);
      assertEquals(3.0, AttackReachResolver.resolveRange(false, Double.NaN, 0.0, 0.0, 0.0).effectiveMax(), 1.0E-6);
   }

   @Test
   void computeMaxReachUsesWeaponAndPing() {
      AttackReachResolver.Range sword = AttackReachResolver.resolveRange(false, 3.0, 6.5, 0.0, 3.0);
      assertEquals(3.475, AttackReachResolver.computeMaxReach(3.05, sword, 34), 1.0E-6);
      AttackReachResolver.Range spear = AttackReachResolver.resolveRange(false, 4.5, 6.5, 0.125, 3.0);
      assertEquals(5.05, AttackReachResolver.computeMaxReach(3.05, spear, 34), 1.0E-6);
   }
}
