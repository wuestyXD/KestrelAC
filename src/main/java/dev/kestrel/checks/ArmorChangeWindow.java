package dev.kestrel.checks;

import java.util.ArrayDeque;

/**
 * Tracks armor slot changes inside a short tick window. Catches both same-tick swaps and
 * staged swaps across adjacent ticks while ignoring normal one-by-one gearing.
 */
public final class ArmorChangeWindow {
   private final ArrayDeque<Long> changes = new ArrayDeque<>();
   private long lastTick = -1L;

   public boolean tooFast(long tick, int minTicks) {
      return this.lastTick >= 0L && tick - this.lastTick < Math.max(1, minTicks);
   }

   public int record(long tick, int windowTicks) {
      int window = Math.max(1, windowTicks);
      while (!this.changes.isEmpty() && tick - this.changes.peekFirst() > window) {
         this.changes.pollFirst();
      }

      this.changes.addLast(tick);
      this.lastTick = tick;
      return this.changes.size();
   }

   public void clear() {
      this.changes.clear();
      this.lastTick = -1L;
   }
}
