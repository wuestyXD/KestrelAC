package dev.kestrel.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ViolationLedgerTest {
   private static final double EPS = 1.0E-9;

   @Test
   void tracksLevelsAndTotal() {
      ViolationLedger ledger = new ViolationLedger();
      ledger.add("Speed", 8.0);
      ledger.add("Speed", 2.5);
      ledger.add("Reach", 4.0);
      assertEquals(10.5, ledger.level("Speed"), EPS);
      assertEquals(10, ledger.floorLevel("Speed"));
      assertEquals(14.5, ledger.total(), EPS);

      ledger.decay("Speed", 3.0);
      assertEquals(7.5, ledger.level("Speed"), EPS);
      assertEquals(11.5, ledger.total(), EPS);

      ledger.decay("Speed", 100.0);
      assertEquals(0.0, ledger.level("Speed"), EPS);
      assertEquals(4.0, ledger.total(), EPS);
   }

   @Test
   void clearRemovesOnlyOneCheckAndSnapshotIsIsolated() {
      ViolationLedger ledger = new ViolationLedger();
      ledger.add("Speed", 5.0);
      ledger.add("Reach", 3.0);
      Map<String, Double> snapshot = ledger.snapshot();
      ledger.add("Speed", 2.0);
      ledger.clear("Reach");

      assertTrue(snapshot.containsKey("Reach"));
      assertEquals(5.0, snapshot.get("Speed"), EPS);
      assertEquals(7.0, ledger.level("Speed"), EPS);
      assertEquals(7.0, ledger.total(), EPS);
      assertEquals(0.0, ledger.level("Reach"), EPS);
   }

   @Test
   void ignoresNonPositiveDecay() {
      ViolationLedger ledger = new ViolationLedger();
      ledger.add("Timer", 2.0);
      ledger.decay("Timer", 0.0);
      ledger.decay("Timer", -5.0);
      assertEquals(2.0, ledger.level("Timer"), EPS);
   }
}
