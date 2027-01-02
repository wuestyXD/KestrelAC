package dev.kestrel.ml.algorithms;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import dev.kestrel.ml.CombatEngine;
import dev.kestrel.ml.PredictionResult;

public final class NetworkAlgorithm implements DetectionAlgorithm {
   private final KestrelAC plugin;

   public NetworkAlgorithm(KestrelAC plugin) {
      this.plugin = plugin;
   }

   @Override
   public String id() {
      return "network";
   }

   @Override
   public boolean isReady(PlayerData data) {
      return this.plugin.getCombatEngine() != null && this.plugin.getCombatEngine().getTotalSamples() >= 30;
   }

   @Override
   public double score(PlayerData data) {
      CombatEngine engine = this.plugin.getCombatEngine();
      if (engine == null) {
         return 0.5;
      }

      PredictionResult prediction = engine.predict(data);
      if (prediction == null) {
         return 0.5;
      }

      return 1.0 - prediction.getConfidence();
   }
}
