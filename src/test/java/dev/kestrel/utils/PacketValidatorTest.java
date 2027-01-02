package dev.kestrel.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class PacketValidatorTest {
   @Test
   void acceptsNormalMovement() {
      assertNull(PacketValidator.movementViolation(10.0, 64.0, -3.5, 45.0F, -30.0F));
      assertNull(PacketValidator.movementViolation(0.0, 64.0, 0.0, 0.0F, 90.0F));
   }

   @Test
   void rejectsNonFiniteValues() {
      assertNotNull(PacketValidator.movementViolation(Double.NaN, 64.0, 0.0, 0.0F, 0.0F));
      assertNotNull(PacketValidator.movementViolation(0.0, 64.0, Double.POSITIVE_INFINITY, 0.0F, 0.0F));
      assertNotNull(PacketValidator.movementViolation(0.0, 64.0, 0.0, Float.NaN, 0.0F));
   }

   @Test
   void rejectsInvalidPitchAndExtremeCoordinates() {
      assertNotNull(PacketValidator.movementViolation(0.0, 64.0, 0.0, 0.0F, 91.0F));
      assertNotNull(PacketValidator.movementViolation(4.0E7, 64.0, 0.0, 0.0F, 0.0F));
      assertEquals("pitch=120.00", PacketValidator.movementViolation(0.0, 64.0, 0.0, 0.0F, 120.0F));
   }

   @Test
   void rejectsNegativeAttackEntityId() {
      assertNull(PacketValidator.entityIdViolation(0));
      assertNull(PacketValidator.entityIdViolation(42));
      assertEquals("entityId=-7", PacketValidator.entityIdViolation(-7));
   }
}
