package dev.kestrel.utils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EntityFlagsTest {
   @Test
   void invisibleBitIsSetAndCleared() {
      byte flags = (byte)(EntityFlags.FLAG_SPRINTING | EntityFlags.FLAG_GLOWING);
      byte hidden = EntityFlags.setInvisible(flags, true);

      assertTrue(EntityFlags.isInvisible(hidden));
      assertTrue((hidden & EntityFlags.FLAG_SPRINTING) != 0);
      assertTrue((hidden & EntityFlags.FLAG_GLOWING) != 0);
      assertFalse(EntityFlags.isInvisible(EntityFlags.setInvisible(hidden, false)));
   }
}