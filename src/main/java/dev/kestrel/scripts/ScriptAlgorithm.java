package dev.kestrel.scripts;

import dev.kestrel.data.PlayerData;
import dev.kestrel.ml.SessionFeatures;
import dev.kestrel.ml.algorithms.DetectionAlgorithm;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ScriptAlgorithm implements DetectionAlgorithm {
   private final ScriptRuntime runtime;
   private final ScriptAlgorithmDefinition definition;

   ScriptAlgorithm(ScriptRuntime runtime, ScriptAlgorithmDefinition definition) {
      this.runtime = runtime;
      this.definition = definition;
   }

   @Override
   public String id() {
      return this.definition.id;
   }

   @Override
   public boolean isReady(PlayerData data) {
      return this.definition.enabled;
   }

   @Override
   public double score(PlayerData data) {
      if (data == null || !this.definition.enabled) {
         return 0.5;
      }

      double[] values = SessionFeatures.extract(data);
      Map<String, Object> features = new LinkedHashMap<>();
      for (int i = 0; i < values.length && i < SessionFeatures.FEATURE_NAMES.length; i++) {
         features.put(SessionFeatures.FEATURE_NAMES[i], values[i]);
      }

      Map<String, Object> variables = new LinkedHashMap<>();
      variables.put("features", features);
      variables.put("values", values);
      variables.put("ping", data.getPing());
      variables.put("totalViolations", data.getTotalViolations());
      variables.put("sessionMinutes", data.getSessionMinutes());
      return this.runtime.evaluateAlgorithm(this.definition, variables);
   }
}
