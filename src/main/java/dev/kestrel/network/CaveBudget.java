package dev.kestrel.network;

final class CaveBudget {
   private CaveBudget() {
   }

   static int perViewer(int configuredPerViewer, int totalPerTick, int viewers) {
      if (viewers <= 0) {
         return 0;
      }

      int share = Math.max(1, totalPerTick / viewers);
      return Math.max(1, Math.min(Math.max(1, configuredPerViewer), share));
   }
}
