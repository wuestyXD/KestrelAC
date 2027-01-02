package dev.kestrel.scripts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScriptRuntimeTest {
   private static ScriptRuntime runtime(List<String> warnings) {
      return new ScriptRuntime(warnings::add, Set.of("speed", "reach"), Set.of("gaussian", "network", "heuristic"));
   }

   @Test
   void checkScriptRegistersFlagsAndKeepsStatePerPlayer() {
      List<String> warnings = new ArrayList<>();
      ScriptRuntime runtime = runtime(warnings);
      String script = "check({"
         + " name: 'TestBurst', type: 'Custom', trigger: 'attack', weight: 3, threshold: 12, cooldownMs: 50,"
         + " handler: function(ctx) {"
         + "   var s = ctx.state;"
         + "   s.hits = (s.hits || 0) + 1;"
         + "   if (s.hits >= 2 && ctx.cps > 5) {"
         + "     return { detail: 'hits=' + s.hits + ' cps=' + ctx.cps, weight: 4 };"
         + "   }"
         + "   return false;"
         + " }"
         + "});";
      assertTrue(runtime.loadCheckScript(script, "burst.js"), warnings.toString());
      ScriptCheckDefinition definition = runtime.check("testburst");
      assertNotNull(definition);
      assertEquals("TestBurst", definition.name);
      assertEquals("Custom", definition.type);
      assertEquals(List.of("attack"), definition.triggers);
      assertEquals(3, definition.weight);
      assertEquals(12.0, definition.threshold, 1.0E-9);
      assertEquals(50.0, definition.cooldownMs, 1.0E-9);

      UUID first = UUID.randomUUID();
      UUID second = UUID.randomUUID();
      Map<String, Object> vars = new HashMap<>();
      vars.put("cps", 6.5);
      assertNull(runtime.evaluateCheck(definition, first, vars));
      ScriptRuntime.FlagResult result = runtime.evaluateCheck(definition, first, vars);
      assertNotNull(result);
      assertEquals("hits=2 cps=6.5", result.detail());
      assertEquals(4, result.weight());

      assertNull(runtime.evaluateCheck(definition, second, vars));
      runtime.clearPlayer(first);
      assertNull(runtime.evaluateCheck(definition, first, vars));
      assertTrue(warnings.isEmpty(), warnings.toString());
   }

   @Test
   void supportsMultipleTriggersAndHostFunctions() {
      List<String> warnings = new ArrayList<>();
      ScriptRuntime runtime = runtime(warnings);
      String script = "check({"
         + " name: 'Multi', trigger: ['move', 'combat_end'],"
         + " handler: function(ctx) {"
         + "   var id = ctx.spawnDecoy({ distance: 2.5 });"
         + "   return 'id=' + id + ' reason=' + ctx.reason + ' v=' + ctx.value;"
         + " }"
         + "});";
      assertTrue(runtime.loadCheckScript(script, "multi.js"), warnings.toString());
      ScriptCheckDefinition definition = runtime.check("multi");
      assertNotNull(definition);
      assertEquals(List.of("move", "combat_end"), definition.triggers);

      Map<String, Object> vars = new HashMap<>();
      vars.put("reason", "kill");
      vars.put("value", 7);
      Map<String, ScriptRuntime.HostFunction> hosts = new HashMap<>();
      hosts.put("spawnDecoy", args -> {
         org.mozilla.javascript.Scriptable options = ScriptRuntime.objectArg(args, 0);
         double distance = ScriptRuntime.numberProperty(options, "distance", 0.0);
         return "decoy-" + distance;
      });
      ScriptRuntime.FlagResult result = runtime.evaluateCheck(definition, UUID.randomUUID(), vars, hosts);
      assertNotNull(result, String.join("\n", warnings));
      assertEquals("id=decoy-2.5 reason=kill v=7", result.detail());
      assertTrue(warnings.isEmpty(), warnings.toString());
   }

   @Test
   void invalidAndReservedChecksAreRejected() {
      List<String> warnings = new ArrayList<>();
      ScriptRuntime runtime = runtime(warnings);
      assertTrue(runtime.loadCheckScript(
         "check({ name: 'Speed', trigger: 'move', handler: function(ctx) { return 'x'; } });", "reserved.js"
      ));
      assertNull(runtime.check("speed"));
      assertTrue(warnings.stream().anyMatch(w -> w.contains("built-in")));

      assertTrue(runtime.loadCheckScript(
         "check({ name: 'Bad Trigger', trigger: 'move', handler: function(ctx) { return 'x'; } });", "badname.js"
      ));
      assertTrue(runtime.loadCheckScript(
         "check({ name: 'BadTrigger', trigger: 'teleport', handler: function(ctx) { return 'x'; } });", "badtrigger.js"
      ));
      assertTrue(runtime.loadCheckScript(
         "check({ name: 'NoHandler', trigger: 'move' });", "nohandler.js"
      ));
      assertTrue(runtime.checks().isEmpty());
      assertFalse(warnings.isEmpty());
   }

   @Test
   void algorithmScriptComputesAndClampsScore() {
      List<String> warnings = new ArrayList<>();
      ScriptRuntime runtime = runtime(warnings);
      String script = "algorithm({"
         + " id: 'MyAlgo',"
         + " score: function(ctx) { return ctx.features.cps * 0.5 + ctx.values[0] * 0.5; }"
         + "});";
      assertTrue(runtime.loadAlgorithmScript(script, "algo.js"), warnings.toString());
      assertEquals(1, runtime.algorithms().size());
      ScriptAlgorithmDefinition definition = runtime.algorithms().get(0);
      assertEquals("myalgo", definition.id);

      Map<String, Object> features = new LinkedHashMap<>();
      features.put("cps", 0.8);
      Map<String, Object> vars = new LinkedHashMap<>();
      vars.put("features", features);
      vars.put("values", new double[]{0.8});
      assertEquals(0.8, runtime.evaluateAlgorithm(definition, vars), 1.0E-9);

      assertTrue(runtime.loadAlgorithmScript("algorithm({ id: 'over', score: function(ctx) { return 5; } });", "over.js"));
      assertTrue(runtime.loadAlgorithmScript("algorithm({ id: 'under', score: function(ctx) { return -1; } });", "under.js"));
      assertTrue(runtime.loadAlgorithmScript("algorithm({ id: 'text', score: function(ctx) { return 'bad'; } });", "text.js"));
      ScriptAlgorithmDefinition over = runtime.algorithms().stream().filter(d -> d.id.equals("over")).findFirst().orElseThrow();
      ScriptAlgorithmDefinition under = runtime.algorithms().stream().filter(d -> d.id.equals("under")).findFirst().orElseThrow();
      ScriptAlgorithmDefinition text = runtime.algorithms().stream().filter(d -> d.id.equals("text")).findFirst().orElseThrow();
      assertEquals(1.0, runtime.evaluateAlgorithm(over, vars), 1.0E-9);
      assertEquals(0.0, runtime.evaluateAlgorithm(under, vars), 1.0E-9);
      assertEquals(0.5, runtime.evaluateAlgorithm(text, vars), 1.0E-9);
      assertNull(runtime.algorithms().stream().filter(d -> d.id.equals("gaussian")).findFirst().orElse(null));
   }

   @Test
   void sandboxBlocksJavaAndStopsInfiniteLoops() {
      List<String> warnings = new ArrayList<>();
      ScriptRuntime runtime = runtime(warnings);
      assertTrue(runtime.loadCheckScript(
         "check({ name: 'JavaAccess', trigger: 'move', handler: function(ctx) { return String(java.lang.System.currentTimeMillis()); } });",
         "java.js"
      ));
      ScriptCheckDefinition javaCheck = runtime.check("javaaccess");
      assertNotNull(javaCheck);
      assertNull(runtime.evaluateCheck(javaCheck, UUID.randomUUID(), new HashMap<>()));
      assertTrue(warnings.stream().anyMatch(w -> w.contains("Script check 'JavaAccess'")));

      assertTrue(runtime.loadCheckScript(
         "check({ name: 'Looper', trigger: 'move', handler: function(ctx) { while (true) {} } });", "loop.js"
      ));
      ScriptCheckDefinition loopCheck = runtime.check("looper");
      assertNotNull(loopCheck);
      long start = System.nanoTime();
      for (int i = 0; i < 10; i++) {
         assertNull(runtime.evaluateCheck(loopCheck, UUID.randomUUID(), new HashMap<>()));
      }

      long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
      assertTrue(elapsedMs < 5000L, "infinite loop was not stopped in time: " + elapsedMs + "ms");
      assertFalse(loopCheck.enabled, "script should be disabled after repeated errors");
   }

   @Test
   void syntaxErrorsAreReportedWithoutBreakingRuntime() {
      List<String> warnings = new ArrayList<>();
      ScriptRuntime runtime = runtime(warnings);
      assertFalse(runtime.loadCheckScript("function broken( {", "broken.js"));
      assertFalse(warnings.isEmpty());
      assertTrue(runtime.loadCheckScript(
         "check({ name: 'Good', trigger: 'move', handler: function(ctx) { return 'ok'; } });", "good.js"
      ));
      assertNotNull(runtime.check("good"));
   }

   @Test
   void bundledExampleScriptsCompile() throws Exception {
      List<String> warnings = new ArrayList<>();
      ScriptRuntime runtime = runtime(warnings);
      String underfoot = new String(
         getClass().getResourceAsStream("/scripts/examples/underfoot_place_check.js.example").readAllBytes(),
         java.nio.charset.StandardCharsets.UTF_8
      );
      String hover = new String(
         getClass().getResourceAsStream("/scripts/examples/elytra_hover_check.js.example").readAllBytes(),
         java.nio.charset.StandardCharsets.UTF_8
      );
      String algorithm = new String(
         getClass().getResourceAsStream("/scripts/examples/custom_algorithm.js.example").readAllBytes(),
         java.nio.charset.StandardCharsets.UTF_8
      );
      assertTrue(runtime.loadCheckScript(underfoot, "underfoot_place_check.js"), warnings.toString());
      assertTrue(runtime.loadCheckScript(hover, "elytra_hover_check.js"), warnings.toString());
      assertTrue(runtime.loadAlgorithmScript(algorithm, "custom_algorithm.js"), warnings.toString());
      assertNotNull(runtime.check("underfootplace"));
      assertNotNull(runtime.check("elytrahoverexample"));
      assertTrue(warnings.isEmpty(), warnings.toString());
   }
}
