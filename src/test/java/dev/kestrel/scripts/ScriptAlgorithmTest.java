package dev.kestrel.scripts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.kestrel.data.PlayerData;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScriptAlgorithmTest {
   private static ScriptRuntime runtime(List<String> warnings) {
      return new ScriptRuntime(warnings::add, Set.of("speed"), Set.of("gaussian", "network", "heuristic"));
   }

   @Test
   void algorithmScoresFromPlayerFeatures() {
      List<String> warnings = new ArrayList<>();
      ScriptRuntime runtime = runtime(warnings);
      assertTrue(runtime.loadAlgorithmScript(
         "algorithm({ id: 'PingAlgo', score: function(ctx) { return ctx.features.ping * 2.0; } });", "pingalgo.js"
      ), warnings.toString());
      ScriptAlgorithmDefinition definition = runtime.algorithms().get(0);
      assertEquals("pingalgo", definition.id);
      ScriptAlgorithm algorithm = new ScriptAlgorithm(runtime, definition);
      assertEquals("pingalgo", algorithm.id());
      assertTrue(algorithm.isReady(null));

      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      data.setPing(120);
      // SessionFeatures.ping = averagePing / 300, script multiplies by 2 -> 0.8.
      assertEquals(0.8, algorithm.score(data), 0.02);
   }

   @Test
   void invalidAlgorithmResultFallsBackToHalf() {
      List<String> warnings = new ArrayList<>();
      ScriptRuntime runtime = runtime(warnings);
      assertTrue(runtime.loadAlgorithmScript("algorithm({ id: 'BrokenValue', score: function(ctx) { return 'no'; } });", "broken.js"));
      ScriptAlgorithmDefinition definition = runtime.algorithms().get(0);
      ScriptAlgorithm algorithm = new ScriptAlgorithm(runtime, definition);
      PlayerData data = new PlayerData(UUID.randomUUID(), "Test");
      assertEquals(0.5, algorithm.score(data), 0.0001);
      assertTrue(warnings.stream().anyMatch(w -> w.toLowerCase().contains("brokenvalue")));
   }
}
