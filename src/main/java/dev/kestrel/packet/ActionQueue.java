package dev.kestrel.packet;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded FIFO queue for packets coming from the Netty thread and drained on the main thread.
 * Preserves arrival order and counts packets that had to be dropped when the producer outran the server.
 */
public final class ActionQueue<T> {
   private final int capacity;
   private final ArrayDeque<T> actions = new ArrayDeque<>();
   private final AtomicInteger dropped = new AtomicInteger();

   public ActionQueue(int capacity) {
      this.capacity = Math.max(1, capacity);
   }

   public synchronized boolean offer(T action) {
      if (action == null) {
         return false;
      }

      if (this.actions.size() >= this.capacity) {
         this.dropped.incrementAndGet();
         return false;
      }

      return this.actions.offer(action);
   }

   public synchronized List<T> drain() {
      if (this.actions.isEmpty()) {
         return List.of();
      }

      List<T> drained = new ArrayList<>(this.actions.size());
      while (!this.actions.isEmpty()) {
         drained.add(this.actions.poll());
      }

      return drained;
   }

   public synchronized int takeDrops() {
      return this.dropped.getAndSet(0);
   }

   public synchronized boolean isEmpty() {
      return this.actions.isEmpty();
   }

   public synchronized int size() {
      return this.actions.size();
   }

   public synchronized void clear() {
      this.actions.clear();
      this.dropped.set(0);
   }
}
