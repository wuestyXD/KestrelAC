package dev.kestrel.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DelayedRefreshSetTest {
   @Test
   void coalescesRequestsAndRespectsCooldownWithoutLosingPendingWork() {
      DelayedRefreshSet<String> refreshes = new DelayedRefreshSet<>();
      assertFalse(refreshes.isDue("viewer", 10_000L, 1_000L));
      refreshes.request("viewer");
      assertTrue(refreshes.isDue("viewer", 10_000L, 1_000L));
      assertFalse(refreshes.isDue("viewer", 10_100L, 1_000L));

      refreshes.request("viewer");
      refreshes.request("viewer");
      assertFalse(refreshes.isDue("viewer", 10_500L, 1_000L));
      assertTrue(refreshes.isDue("viewer", 11_000L, 1_000L));
      assertFalse(refreshes.isDue("viewer", 11_100L, 1_000L));
   }

   @Test
   void removeForgetsViewerState() {
      DelayedRefreshSet<String> refreshes = new DelayedRefreshSet<>();
      refreshes.request("viewer");
      assertTrue(refreshes.isDue("viewer", 0L, 1_000L));
      refreshes.remove("viewer");
      refreshes.request("viewer");
      assertTrue(refreshes.isDue("viewer", 100L, 1_000L));
   }
}
