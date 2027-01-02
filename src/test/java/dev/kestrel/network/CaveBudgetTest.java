package dev.kestrel.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CaveBudgetTest {
   @Test
   void distributesGlobalBudgetAcrossViewers() {
      assertEquals(80, CaveBudget.perViewer(80, 400, 1));
      assertEquals(80, CaveBudget.perViewer(80, 400, 5));
      assertEquals(8, CaveBudget.perViewer(80, 400, 50));
      assertEquals(1, CaveBudget.perViewer(80, 400, 1000));
      assertEquals(0, CaveBudget.perViewer(80, 400, 0));
   }
}
