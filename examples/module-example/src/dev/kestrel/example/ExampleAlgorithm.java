package dev.kestrel.example;

import dev.kestrel.data.PlayerData;
import dev.kestrel.ml.algorithms.DetectionAlgorithm;

/**
 * Example external algorithm. Enable it in algorithms.yml:
 *   algorithms: [gaussian, example]
 */
public final class ExampleAlgorithm implements DetectionAlgorithm {
   @Override
   public String id() {
      return "example";
   }

   @Override
   public boolean isReady(PlayerData data) {
      return data != null && data.getAttackCount() > 0;
   }

   @Override
   public double score(PlayerData data) {
      double cps = Math.min(1.0, Math.max(0.0, data.getCps() / 20.0));
      double angle = Math.min(1.0, Math.max(0.0, data.getAvgAttackAngle() / 45.0));
      return Math.max(0.0, Math.min(1.0, 0.35 + 0.35 * cps + 0.30 * angle));
   }
}
