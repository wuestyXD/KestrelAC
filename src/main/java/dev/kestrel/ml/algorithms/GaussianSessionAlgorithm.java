package dev.kestrel.ml.algorithms;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import dev.kestrel.ml.LearningEngine;

public final class GaussianSessionAlgorithm implements DetectionAlgorithm {
   private final KestrelAC plugin;

   public GaussianSessionAlgorithm(KestrelAC plugin) {
      this.plugin = plugin;
   }

   @Override
   public String id() {
      return "gaussian";
   }

   @Override
   public boolean isReady(PlayerData data) {
      LearningEngine learning = this.plugin.getLearningEngine();
      return learning != null && learning.isTrusted();
   }

   @Override
   public double score(PlayerData data) {
      LearningEngine learning = this.plugin.getLearningEngine();
      if (learning == null || !learning.isTrusted()) {
         return 0.5;
      }

      return learning.predict(data);
   }
}
