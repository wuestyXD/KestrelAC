package dev.kestrel.packet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ActionQueueTest {
   @Test
   void preservesFifoOrderAcrossDrains() {
      ActionQueue<String> queue = new ActionQueue<>(8);
      assertTrue(queue.offer("move"));
      assertTrue(queue.offer("attack"));
      assertTrue(queue.offer("move"));

      assertEquals(List.of("move", "attack", "move"), queue.drain());
      assertTrue(queue.isEmpty());

      assertTrue(queue.offer("look"));
      assertEquals(List.of("look"), queue.drain());
   }

   @Test
   void dropsPacketsBeyondCapacityAndCountsThem() {
      ActionQueue<Integer> queue = new ActionQueue<>(2);
      assertTrue(queue.offer(1));
      assertTrue(queue.offer(2));
      assertFalse(queue.offer(3));
      assertFalse(queue.offer(4));

      assertEquals(2, queue.takeDrops());
      assertEquals(0, queue.takeDrops());
      assertEquals(List.of(1, 2), queue.drain());
   }

   @Test
   void clearRemovesPendingPacketsAndDrops() {
      ActionQueue<Integer> queue = new ActionQueue<>(1);
      queue.offer(1);
      queue.offer(2);
      queue.clear();

      assertTrue(queue.isEmpty());
      assertEquals(0, queue.takeDrops());
      assertTrue(queue.drain().isEmpty());
   }
}
