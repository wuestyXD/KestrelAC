package dev.kestrel.network;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Ordered work queue with O(1) membership checks. Keeping the queue and membership set in one
 * place makes removals (pruning, chunk unload) update both structures together.
 */
final class CaveBlockQueue<T> {
   private final ArrayDeque<T> queue = new ArrayDeque<>();
   private final Set<T> queued = new HashSet<>();

   boolean enqueue(T value, boolean front) {
      if (!this.queued.add(value)) {
         return false;
      }

      if (front) {
         this.queue.addFirst(value);
      } else {
         this.queue.addLast(value);
      }

      return true;
   }

   T poll() {
      T value = this.queue.poll();
      if (value != null) {
         this.queued.remove(value);
      }

      return value;
   }

   @SuppressWarnings("unchecked")
   void removeAll(Collection<?> values) {
      if (values.isEmpty() || this.queued.isEmpty()) {
         return;
      }

      Set<T> toRemove = new HashSet<>();
      for (Object value : values) {
         if (this.queued.contains(value)) {
            toRemove.add((T)value);
         }
      }

      if (toRemove.isEmpty()) {
         return;
      }

      this.queued.removeAll(toRemove);
      this.queue.removeIf(toRemove::contains);
   }

   void clear() {
      this.queue.clear();
      this.queued.clear();
   }

   boolean isEmpty() {
      return this.queue.isEmpty();
   }

   int size() {
      return this.queue.size();
   }

   boolean isQueued(T value) {
      return this.queued.contains(value);
   }
}
