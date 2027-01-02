package dev.kestrel.ml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import dev.kestrel.data.PlayerData;
import org.junit.jupiter.api.Test;

class SessionFeaturesTest {
   @Test
   void extractsSixteenFeatures() {
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      assertEquals(SessionFeatures.FEATURE_COUNT, SessionFeatures.extract(data).length);
   }

   @Test
   void storeRespectsCapacity() {
      SessionStore store = new SessionStore(10, SessionFeatures.FEATURE_COUNT);
      double[] values = new double[SessionFeatures.FEATURE_COUNT];

      for (int i = 0; i < 20; i++) {
         store.add(values, i % 2 == 0);
      }

      assertEquals(10, store.size());
   }

   @Test
   void storeDoesNotAllocateFullCapacityAtStartup() {
      SessionStore store = new SessionStore(1000000, SessionFeatures.FEATURE_COUNT);

      assertEquals(16, store.getAllocatedCapacity());
      assertTrue(store.getEstimatedBytes() < 1024 * 1024L);
   }

   @Test
   void storeGrowsOnlyWhenNeeded() {
      SessionStore store = new SessionStore(1000, 1);
      double[] values = new double[]{0.5};

      for (int i = 0; i < 17; i++) {
         store.add(values, false);
      }

      assertEquals(32, store.getAllocatedCapacity());
   }

   @Test
   void storeSumsAreKeptWhenOldSampleIsReplaced() {
      SessionStore store = new SessionStore(2, 2);
      store.add(new double[]{1.0, 1.0}, true);
      store.add(new double[]{2.0, 2.0}, false);
      store.add(new double[]{3.0, 3.0}, true);

      assertEquals(2, store.size());
      assertEquals(1, store.cheatCount());
      assertEquals(1, store.legitCount());
      assertEquals(3.0, store.classSum(true)[0]);
      assertEquals(9.0, store.classSquareSum(true)[0]);
      assertEquals(2.0, store.classSum(false)[0]);
      assertEquals(4.0, store.classSquareSum(false)[0]);
   }
}