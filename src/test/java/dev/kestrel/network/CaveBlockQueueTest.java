package dev.kestrel.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class CaveBlockQueueTest {
   @Test
   void deduplicatesAndPreservesFrontAndBackOrder() {
      CaveBlockQueue<String> queue = new CaveBlockQueue<>();
      assertTrue(queue.enqueue("middle", false));
      assertTrue(queue.enqueue("first", true));
      assertTrue(queue.enqueue("last", false));
      assertFalse(queue.enqueue("middle", true));
      assertEquals(3, queue.size());
      assertTrue(queue.isQueued("middle"));

      assertEquals("first", queue.poll());
      assertEquals("middle", queue.poll());
      assertEquals("last", queue.poll());
      assertNull(queue.poll());
      assertFalse(queue.isQueued("last"));
   }

   @Test
   void removeAllClearsMembershipSoPositionsCanBeRequeuedAfterPrune() {
      CaveBlockQueue<String> queue = new CaveBlockQueue<>();
      queue.enqueue("near", false);
      queue.enqueue("far-1", false);
      queue.enqueue("far-2", false);

      queue.removeAll(Set.of("far-1", "far-2"));

      assertFalse(queue.isQueued("far-1"));
      assertFalse(queue.isQueued("far-2"));
      assertEquals("near", queue.poll());
      assertTrue(queue.enqueue("far-1", false));
      assertEquals("far-1", queue.poll());
   }

   @Test
   void removeAllAlsoClearsChunkUnloadEntriesAndPreventsDuplicates() {
      CaveBlockQueue<String> queue = new CaveBlockQueue<>();
      queue.enqueue("a", false);
      queue.enqueue("b", false);
      queue.removeAll(Set.of("a"));

      assertEquals(1, queue.size());
      assertTrue(queue.enqueue("a", false));
      assertFalse(queue.enqueue("a", false));
      assertEquals("b", queue.poll());
      assertEquals("a", queue.poll());
   }

   @Test
   void clearDropsQueueAndMembership() {
      CaveBlockQueue<String> queue = new CaveBlockQueue<>();
      queue.enqueue("a", false);
      queue.enqueue("b", false);
      queue.clear();
      assertTrue(queue.isEmpty());
      assertFalse(queue.isQueued("a"));
      assertTrue(queue.enqueue("a", true));
   }
}
