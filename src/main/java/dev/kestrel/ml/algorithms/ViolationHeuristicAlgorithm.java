package dev.kestrel.ml.algorithms;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;

public final class ViolationHeuristicAlgorithm implements DetectionAlgorithm {
   private final KestrelAC plugin;

   public ViolationHeuristicAlgorithm(KestrelAC plugin) {
      this.plugin = plugin;
   }

   @Override
   public String id() {
      return "heuristic";
   }

   @Override
   public boolean isReady(PlayerData data) {
      return true;
   }

   @Override
   public double score(PlayerData data) {
      double threshold = Math.max(1.0, this.plugin.getKestrelConfig().getFlagThreshold());
      return Math.max(0.0, Math.min(1.0, data.getTotalViolations() / threshold));
   }
}
