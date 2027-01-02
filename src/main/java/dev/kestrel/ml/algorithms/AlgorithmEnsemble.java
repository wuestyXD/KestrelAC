package dev.kestrel.ml.algorithms;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AlgorithmEnsemble {
   private final KestrelAC plugin;
   private final List<DetectionAlgorithm> algorithms = new ArrayList<>();

   public AlgorithmEnsemble(KestrelAC plugin) {
      this.plugin = plugin;
      this.register(new GaussianSessionAlgorithm(plugin));
      this.register(new NetworkAlgorithm(plugin));
      this.register(new ViolationHeuristicAlgorithm(plugin));
   }

   public boolean register(DetectionAlgorithm algorithm) {
      if (algorithm == null) {
         return false;
      }

      for (DetectionAlgorithm existing : this.algorithms) {
         if (existing.id().equalsIgnoreCase(algorithm.id())) {
            return false;
         }
      }

      return this.algorithms.add(algorithm);
   }

   public boolean unregister(String id) {
      if (id == null) {
         return false;
      }

      return this.algorithms.removeIf(algorithm -> algorithm.id().equalsIgnoreCase(id));
   }

   public List<String> registeredIds() {
      List<String> result = new ArrayList<>();
      for (DetectionAlgorithm algorithm : this.algorithms) {
         result.add(algorithm.id());
      }

      return result;
   }

   public List<String> enabledIds() {
      List<String> configured = this.plugin.getKestrelConfig().getEngineAlgorithms();
      List<String> result = new ArrayList<>();
      if (configured == null || configured.isEmpty()) {
         result.add("gaussian");
         return result;
      }

      for (String value : configured) {
         if (value != null && !value.isBlank()) {
            result.add(value.trim().toLowerCase(Locale.ROOT));
         }
      }

      return result.isEmpty() ? List.of("gaussian") : result;
   }

   public double score(PlayerData data) {
      List<String> enabled = this.enabledIds();
      double sum = 0.0;
      int count = 0;

      for (DetectionAlgorithm algorithm : this.algorithms) {
         if (!enabled.contains(algorithm.id().toLowerCase(Locale.ROOT))) { continue; }
         if (!algorithm.isReady(data)) {
            continue;
         }

         sum += algorithm.score(data);
         count++;
      }

      if (count == 0) {
         return 0.5;
      }

      return sum / count;
   }
}
