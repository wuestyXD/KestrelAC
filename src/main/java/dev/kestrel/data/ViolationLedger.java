package dev.kestrel.data;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Synchronized violation levels per check with a running total. Keeps snapshots isolated from
 * later updates so async readers cannot see a map being mutated.
 */
public final class ViolationLedger {
   private final Map<String, Double> levels = new LinkedHashMap<>();
   private double total;

   public synchronized void add(String check, double weight) {
      this.levels.merge(check, weight, Double::sum);
      this.total += weight;
   }

   public synchronized void decay(String check, double amount) {
      if (amount <= 0.0) {
         return;
      }

      double level = this.levels.getOrDefault(check, 0.0);
      if (level <= 0.0) {
         return;
      }

      double removed = Math.min(level, amount);
      double next = level - removed;
      if (next <= 0.0) {
         this.levels.remove(check);
      } else {
         this.levels.put(check, next);
      }

      this.total = Math.max(0.0, this.total - removed);
   }

   public synchronized void clear(String check) {
      Double removed = this.levels.remove(check);
      if (removed != null) {
         this.total = Math.max(0.0, this.total - removed);
      }
   }

   public synchronized double level(String check) {
      return this.levels.getOrDefault(check, 0.0);
   }

   public synchronized int floorLevel(String check) {
      return (int)Math.floor(this.level(check));
   }

   public synchronized double total() {
      return this.total;
   }

   public synchronized Map<String, Double> snapshot() {
      return Collections.unmodifiableMap(new LinkedHashMap<>(this.levels));
   }
}
