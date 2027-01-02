package dev.kestrel.network;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Coalesces frequent invalidation requests per key and ensures each key is refreshed at most once
 * per cooldown, without losing a request made during the cooldown window.
 */
final class DelayedRefreshSet<T> {
   private final Set<T> pending = new HashSet<>();
   private final Map<T, Long> lastRefresh = new HashMap<>();

   void request(T key) {
      this.pending.add(key);
   }

   boolean isDue(T key, long now, long cooldownMs) {
      if (!this.pending.contains(key)) {
         return false;
      }

      Long last = this.lastRefresh.get(key);
      if (last != null && now - last < cooldownMs) {
         return false;
      }

      this.pending.remove(key);
      this.lastRefresh.put(key, now);
      return true;
   }

   void remove(T key) {
      this.pending.remove(key);
      this.lastRefresh.remove(key);
   }

   void clear() {
      this.pending.clear();
      this.lastRefresh.clear();
   }
}
