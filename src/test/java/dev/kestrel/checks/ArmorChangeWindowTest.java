package dev.kestrel.checks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ArmorChangeWindowTest {
   @Test
   void detectsSameTickAndStagedSwaps() {
      ArmorChangeWindow window = new ArmorChangeWindow();
      assertFalse(window.tooFast(10L, 1));
      assertEquals(1, window.record(10L, 4));
      assertTrue(window.tooFast(10L, 1));
      assertEquals(2, window.record(11L, 4));
      assertEquals(3, window.record(12L, 4));
   }

   @Test
   void ignoresNormalArmorChangesOverTime() {
      ArmorChangeWindow window = new ArmorChangeWindow();
      assertEquals(1, window.record(10L, 4));
      assertFalse(window.tooFast(25L, 1));
      assertEquals(1, window.record(25L, 4));
      assertEquals(2, window.record(28L, 4));
      assertEquals(1, window.record(40L, 4));
      window.clear();
      assertFalse(window.tooFast(40L, 1));
   }
}
