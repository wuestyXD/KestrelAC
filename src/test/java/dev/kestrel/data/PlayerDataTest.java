package dev.kestrel.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlayerDataTest {
   @Test
   void aimRotationOnStationaryTargetFlagsAfterRepeatedHits() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      String result = null;
      for (int i = 0; i < 4; i++) {
         double radians = Math.toRadians(i * 5.0);
         result = data.registerAimAttack(7, 0.0, 64.0, 3.0, Math.sin(radians), 0.0, Math.cos(radians), 4.0, 1000L + i * 200L);
         if (i < 3) {
            assertNull(result);
         }
      }

      assertNotNull(result);
      assertTrue(result.contains("aimRotation"));
   }

   @Test
   void aimRotationIgnoresStillLookAndMovingTargets() {
      PlayerData still = new PlayerData(UUID.randomUUID(), "Still");
      for (int i = 0; i < 6; i++) {
         assertNull(still.registerAimAttack(7, 0.0, 64.0, 3.0, 0.0, 0.0, 1.0, 4.0, 1000L + i * 200L));
      }

      PlayerData moving = new PlayerData(UUID.randomUUID(), "Moving");
      for (int i = 0; i < 6; i++) {
         double radians = Math.toRadians(i * 5.0);
         assertNull(moving.registerAimAttack(7, i * 0.5, 64.0, 3.0, Math.sin(radians), 0.0, Math.cos(radians), 4.0, 1000L + i * 200L));
      }

      PlayerData offAim = new PlayerData(UUID.randomUUID(), "OffAim");
      for (int i = 0; i < 6; i++) {
         double radians = Math.toRadians(i * 5.0);
         assertNull(offAim.registerAimAttack(7, 0.0, 64.0, 3.0, Math.sin(radians), 0.0, Math.cos(radians), 50.0, 1000L + i * 200L));
      }
   }

   @Test
   void watchLevelClampsAndDecays() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      assertEquals(0.0, data.getWatchLevel(), 1.0E-9);
      assertEquals(35.0, data.addWatch(35.0), 1.0E-9);
      assertEquals(100.0, data.addWatch(200.0), 1.0E-9);
      data.decayWatch(1.0);
      assertEquals(99.0, data.getWatchLevel(), 1.0E-9);
      data.decayWatch(500.0);
      assertEquals(0.0, data.getWatchLevel(), 1.0E-9);
      assertEquals(0.0, data.addWatch(-5.0), 1.0E-9);
      assertEquals(0.0, data.addWatch(Double.NaN), 1.0E-9);
   }

   @Test
   void violationDecayReducesTotal() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      data.addViolation("Speed", 10.0);
      assertEquals(10.0, data.getTotalViolations());

      data.decayViolation("Speed", 4.0);
      assertEquals(6.0, data.getViolationLevel("Speed"));
      assertEquals(6.0, data.getTotalViolations());
   }

   @Test
   void decayRemovesEmptyViolations() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      data.addViolation("Speed", 2.0);
      data.decayViolation("Speed", 5.0);

      assertEquals(0.0, data.getViolationLevel("Speed"));
      assertEquals(0.0, data.getTotalViolations());
   }

   @Test
   void fallWindowKeepsOnlyRecentFalls() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      data.registerFallDamage(true, 5.0);
      data.registerFallDamage(false, 5.0);
      data.trimFallWindow(2);

      assertEquals(2, data.getFallWindowSize());
      assertEquals(0.5, data.getFallDamageRatio());
   }

   @Test
   void scaffoldWindowKeepsOnlyRecentPlacements() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      data.registerBlockPlace(true);
      data.registerBlockPlace(true);
      data.registerBlockPlace(false);
      data.trimScaffoldWindow(2);

      assertEquals(2, data.getScaffoldWindowSize());
      assertEquals(0.5, data.getScaffoldRatio());
   }

   @Test
   void movementDropsCanBeTracked() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      data.addMovementDrops(5);
      data.addMovementDrops(0);
      data.incrementMovementDrops();
      assertEquals(6, data.getMovementDrops());

      data.resetMovementDrops();
      assertEquals(0, data.getMovementDrops());
   }

   @Test
   void recentMultiTargetRatioCountsSwitches() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      UUID first = UUID.randomUUID();
      UUID second = UUID.randomUUID();

      data.registerHit(3.0, 1.0, first);
      data.registerHit(3.0, 1.0, second);
      data.registerHit(3.0, 1.0, second);
      data.registerHit(3.0, 1.0, second);

      double ratio = data.getRecentMultiTargetRatio();
      assertTrue(ratio > 0.3 && ratio < 0.4);
   }

   @Test
   void hitboxMissStreakResetsOnHit() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      assertEquals(1, data.registerHitboxResult(false));
      assertEquals(2, data.registerHitboxResult(false));
      assertEquals(0, data.registerHitboxResult(true));
      assertEquals(1, data.registerHitboxResult(false));
   }

   @Test
   void fallFlyingActionsAreCountedInsideWindow() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      assertEquals(1, data.registerFallFlying(1000L, 2500L));
      assertEquals(2, data.registerFallFlying(1500L, 2500L));
      assertEquals(3, data.registerFallFlying(2000L, 2500L));
      assertEquals(1, data.registerFallFlying(5000L, 2500L));
      data.resetFallFlyingCount();
      assertEquals(1, data.registerFallFlying(5100L, 2500L));
   }

   @Test
   void yawDeltaWrapsAcrossBoundary() {
      assertEquals(10.0, PlayerData.wrapYawDelta(175.0F, -175.0F), 1.0E-6);
      assertEquals(-10.0, PlayerData.wrapYawDelta(-175.0F, 175.0F), 1.0E-6);
      assertEquals(180.0, PlayerData.wrapYawDelta(0.0F, 180.0F), 1.0E-6);
      assertEquals(0.0, PlayerData.wrapYawDelta(45.0F, 45.0F), 1.0E-6);
   }

   @Test
   void snapAttackFlagsAfterEnoughFastRotations() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      String result = null;
      for (int i = 0; i < 4; i++) {
         long time = 1000L + i * 300L;
         data.recordRotation(time, 75.0, 0.0);
         result = data.registerSnapAttack(time + 20L, 60.0, 120L, 4, 2500L);
         if (i < 3) {
            assertNull(result);
         }
      }

      assertNotNull(result);
      assertTrue(result.contains("aimSnap"));
   }

   @Test
   void snapAttackIgnoresSmallStaleAndResetRotations() {
      PlayerData small = new PlayerData(UUID.randomUUID(), "Small");
      small.recordRotation(1000L, 30.0, 0.0);
      assertNull(small.registerSnapAttack(1010L, 60.0, 120L, 4, 2500L));

      PlayerData stale = new PlayerData(UUID.randomUUID(), "Stale");
      stale.recordRotation(1000L, 70.0, 0.0);
      assertNull(stale.registerSnapAttack(2000L, 60.0, 120L, 4, 2500L));

      PlayerData reset = new PlayerData(UUID.randomUUID(), "Reset");
      assertNull(reset.registerSnapAttack(1000L, 60.0, 120L, 4, 2500L));
      assertNull(reset.registerSnapAttack(2000L, 60.0, 120L, 4, 2500L));
      assertNull(reset.registerSnapAttack(3000L, 60.0, 120L, 4, 2500L));
      reset.recordRotation(3990L, 70.0, 0.0);
      assertNull(reset.registerSnapAttack(4000L, 60.0, 120L, 4, 2500L));
   }

   @Test
   void targetBurstCountsDistinctTargetsInsideWindow() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      UUID first = UUID.randomUUID();
      UUID second = UUID.randomUUID();
      UUID third = UUID.randomUUID();
      assertNull(data.registerTargetBurst(first, 1000L, 3, 600L));
      assertNull(data.registerTargetBurst(first, 1050L, 3, 600L));
      assertNull(data.registerTargetBurst(second, 1100L, 3, 600L));
      String result = data.registerTargetBurst(third, 1200L, 3, 600L);
      assertNotNull(result);
      assertTrue(result.contains("multiTarget distinct=3"));
      assertNull(data.registerTargetBurst(third, 1300L, 3, 600L));

      PlayerData repeating = new PlayerData(UUID.randomUUID(), "Repeat");
      for (int i = 0; i < 6; i++) {
         assertNull(repeating.registerTargetBurst(i % 2 == 0 ? first : second, 1000L + i * 50L, 3, 600L));
      }

      PlayerData old = new PlayerData(UUID.randomUUID(), "Old");
      assertNull(old.registerTargetBurst(first, 1000L, 3, 600L));
      assertNull(old.registerTargetBurst(second, 1700L, 3, 600L));
      assertNull(old.registerTargetBurst(third, 1800L, 3, 600L));
   }
}