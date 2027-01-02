package dev.kestrel.scripts;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;

/**
 * Sandboxed JavaScript runtime for custom checks and algorithms. No Java classes are exposed to
 * scripts: handlers receive plain JS objects built from maps and must return plain JS values.
 */
public final class ScriptRuntime {
   public interface HostFunction {
      Object call(Object[] args);
   }

   public static final Set<String> TRIGGERS = Set.of(
      "move", "attack", "block_place", "block_break", "use_item", "inventory_click", "combat_end"
   );
   private static final long EXECUTION_LIMIT_NANOS = 25_000_000L;
   private static final int MAX_SCRIPT_ERRORS = 10;
   private static final int MAX_DETAIL_LENGTH = 200;

   private final Consumer<String> warnings;
   private final Set<String> reservedCheckNames;
   private final Set<String> reservedAlgorithmIds;
   private final SandboxContextFactory factory = new SandboxContextFactory();
   private final Map<String, ScriptCheckDefinition> checks = new LinkedHashMap<>();
   private final Map<String, ScriptAlgorithmDefinition> algorithms = new LinkedHashMap<>();

   public ScriptRuntime(Consumer<String> warnings, Set<String> reservedCheckNames, Set<String> reservedAlgorithmIds) {
      this.warnings = warnings == null ? message -> {
      } : warnings;
      this.reservedCheckNames = reservedCheckNames == null ? Set.of() : reservedCheckNames;
      this.reservedAlgorithmIds = reservedAlgorithmIds == null ? Set.of() : reservedAlgorithmIds;
   }

   public synchronized boolean loadCheckScript(String source, String origin) {
      return this.load(source, origin, true);
   }

   public synchronized boolean loadAlgorithmScript(String source, String origin) {
      return this.load(source, origin, false);
   }

   private boolean load(String source, String origin, boolean checkMode) {
      if (source == null || source.isBlank()) {
         return false;
      }

      try {
         return this.factory.call(cx -> {
            this.factory.begin();
            try {
               Scriptable scope = cx.initStandardObjects();
               this.harden(scope);
               this.installRegistration(cx, scope, checkMode, origin);
               cx.evaluateString(scope, source, origin, 1, null);
               return true;
            } catch (Throwable error) {
               this.warn("Failed to load " + origin + ": " + describe(error));
               return false;
            } finally {
               this.factory.end();
            }
         });
      } catch (Throwable error) {
         this.warn("Failed to load " + origin + ": " + describe(error));
         return false;
      }
   }

   private void installRegistration(Context cx, Scriptable scope, boolean checkMode, String origin) {
      BaseFunction function = new BaseFunction() {
         @Override
         public Object call(Context context, Scriptable callScope, Scriptable thisObj, Object[] args) {
            if (args.length < 1 || !(args[0] instanceof Scriptable config)) {
               ScriptRuntime.this.warn(origin + ": " + (checkMode ? "check" : "algorithm") + "(...) expects a config object");
               return Undefined.instance;
            }

            if (checkMode) {
               ScriptRuntime.this.registerCheck(config, scope, origin);
            } else {
               ScriptRuntime.this.registerAlgorithm(config, scope, origin);
            }

            return Undefined.instance;
         }
      };
      ScriptableObject.putProperty(scope, checkMode ? "check" : "algorithm", function);
   }

   private void harden(Scriptable scope) {
      String[] blocked = new String[]{
         "Packages", "java", "javax", "org", "com", "net", "edu", "JavaAdapter", "importPackage", "importClass",
         "load", "loadClass", "readFile", "readUrl", "runCommand", "spawn", "sync", "quit", "environment", "getClass"
      };
      for (String name : blocked) {
         ScriptableObject.deleteProperty(scope, name);
      }
   }

   private void registerCheck(Scriptable config, Scriptable scope, String origin) {
      String name = stringProperty(config, "name");
      if (name == null || !name.matches("[A-Za-z][A-Za-z0-9_]{1,31}")) {
         this.warn(origin + ": check 'name' must match [A-Za-z][A-Za-z0-9_]{1,31}");
         return;
      }

      String key = name.toLowerCase(Locale.ROOT);
      if (this.reservedCheckNames.contains(key)) {
         this.warn(origin + ": check '" + name + "' conflicts with a built-in check");
         return;
      }

      if (this.checks.containsKey(key)) {
         this.warn(origin + ": duplicate check '" + name + "'");
         return;
      }

      List<String> triggers = new ArrayList<>();
      Object triggerValue = getProperty(config, "trigger");
      if (triggerValue instanceof CharSequence) {
         triggers.add(triggerValue.toString().toLowerCase(Locale.ROOT));
      } else if (triggerValue instanceof Scriptable array && !(triggerValue instanceof Function)) {
         for (int i = 0; i < 32; i++) {
            Object element = ScriptableObject.getProperty(array, i);
            if (element == null || element == Undefined.instance || element == Scriptable.NOT_FOUND) {
               break;
            }

            triggers.add(String.valueOf(element).toLowerCase(Locale.ROOT));
         }
      }

      if (triggers.isEmpty()) {
         this.warn(origin + ": check '" + name + "' needs a trigger (" + String.join(", ", TRIGGERS) + ")");
         return;
      }

      for (String trigger : triggers) {
         if (!TRIGGERS.contains(trigger)) {
            this.warn(origin + ": check '" + name + "' has unknown trigger '" + trigger + "'");
            return;
         }
      }

      Object handlerValue = getProperty(config, "handler");
      if (!(handlerValue instanceof Function handler)) {
         this.warn(origin + ": check '" + name + "' needs a handler function");
         return;
      }

      if (!booleanProperty(config, "enabled", true)) {
         return;
      }

      String type = stringProperty(config, "type");
      if (type == null || type.isBlank()) {
         type = "Script";
      }

      int weight = clampInt((int)Math.round(numberProperty(config, "weight", 2.0)), 1, 10);
      double threshold = numberProperty(config, "threshold", Double.NaN);
      double cooldownMs = Math.max(0.0, numberProperty(config, "cooldownMs", 0.0));
      this.checks.put(key, new ScriptCheckDefinition(name, type, triggers, weight, threshold, cooldownMs, handler, scope, origin));
   }

   private void registerAlgorithm(Scriptable config, Scriptable scope, String origin) {
      String id = stringProperty(config, "id");
      if (id == null) {
         this.warn(origin + ": algorithm needs 'id'");
         return;
      }

      id = id.trim().toLowerCase(Locale.ROOT);
      if (!id.matches("[a-z0-9_\\-]{2,32}")) {
         this.warn(origin + ": algorithm id must match [a-z0-9_-]{2,32}");
         return;
      }

      if (this.reservedAlgorithmIds.contains(id)) {
         this.warn(origin + ": algorithm '" + id + "' conflicts with a built-in algorithm");
         return;
      }

      if (this.algorithms.containsKey(id)) {
         this.warn(origin + ": duplicate algorithm '" + id + "'");
         return;
      }

      Object scoreValue = getProperty(config, "score");
      if (!(scoreValue instanceof Function score)) {
         this.warn(origin + ": algorithm '" + id + "' needs a score function");
         return;
      }

      if (!booleanProperty(config, "enabled", true)) {
         return;
      }

      this.algorithms.put(id, new ScriptAlgorithmDefinition(id, score, scope, origin));
   }

   public synchronized FlagResult evaluateCheck(ScriptCheckDefinition definition, UUID playerId, Map<String, Object> variables) {
      return this.evaluateCheck(definition, playerId, variables, null);
   }

   public synchronized FlagResult evaluateCheck(
      ScriptCheckDefinition definition, UUID playerId, Map<String, Object> variables, Map<String, HostFunction> hostFunctions
   ) {
      if (definition == null || !definition.enabled) {
         return null;
      }

      try {
         return this.factory.call(cx -> {
            this.factory.begin();
            try {
               Object state = definition.states.get(playerId);
               if (state == null) {
                  state = cx.newObject(definition.scope);
                  definition.states.put(playerId, state);
               }

               Scriptable context = this.buildContext(cx, definition.scope, variables, (Scriptable)state, hostFunctions);
               Object result = definition.handler.call(cx, definition.scope, definition.scope, new Object[]{context});
               return this.convertFlagResult(definition, result);
            } catch (Throwable error) {
               this.failCheck(definition, error);
               return null;
            } finally {
               this.factory.end();
            }
         });
      } catch (Throwable error) {
         this.failCheck(definition, error);
         return null;
      }
   }

   public synchronized double evaluateAlgorithm(ScriptAlgorithmDefinition definition, Map<String, Object> variables) {
      if (definition == null || !definition.enabled) {
         return 0.5;
      }

      try {
         return this.factory.call(cx -> {
            this.factory.begin();
            try {
               Scriptable context = this.buildContext(cx, definition.scope, variables, null, null);
               Object result = definition.score.call(cx, definition.scope, definition.scope, new Object[]{context});
               if (!(result instanceof Number number)) {
                  this.failAlgorithm(definition, "score must return a number between 0 and 1");
                  return 0.5;
               }

               double value = number.doubleValue();
               if (!Double.isFinite(value)) {
                  this.failAlgorithm(definition, "score returned a non-finite number");
                  return 0.5;
               }

               return Math.max(0.0, Math.min(1.0, value));
            } catch (Throwable error) {
               this.failAlgorithm(definition, describe(error));
               return 0.5;
            } finally {
               this.factory.end();
            }
         });
      } catch (Throwable error) {
         this.failAlgorithm(definition, describe(error));
         return 0.5;
      }
   }

   private Scriptable buildContext(
      Context cx, Scriptable scope, Map<String, Object> variables, Scriptable state, Map<String, HostFunction> hostFunctions
   ) {
      Scriptable context = cx.newObject(scope);
      if (variables != null) {
         for (Map.Entry<String, Object> entry : variables.entrySet()) {
            ScriptableObject.putProperty(context, entry.getKey(), toJsValue(cx, scope, entry.getValue()));
         }
      }

      if (state != null) {
         ScriptableObject.putProperty(context, "state", state);
      }

      if (hostFunctions != null) {
         for (Map.Entry<String, HostFunction> entry : hostFunctions.entrySet()) {
            HostFunction host = entry.getValue();
            BaseFunction function = new BaseFunction() {
               @Override
               public Object call(Context context, Scriptable callScope, Scriptable thisObj, Object[] args) {
                  Object value = host.call(args == null ? new Object[0] : args);
                  return toJsValue(context, callScope, value);
               }
            };
            ScriptableObject.putProperty(context, entry.getKey(), function);
         }
      }

      return context;
   }

   private static Object toJsValue(Context cx, Scriptable scope, Object value) {
      if (value == null) {
         return null;
      }

      if (value instanceof Map<?, ?> map) {
         Scriptable object = cx.newObject(scope);
         for (Map.Entry<?, ?> entry : map.entrySet()) {
            ScriptableObject.putProperty(object, String.valueOf(entry.getKey()), toJsValue(cx, scope, entry.getValue()));
         }

         return object;
      }

      if (value instanceof Iterable<?> iterable) {
         List<Object> values = new ArrayList<>();
         for (Object element : iterable) {
            values.add(toJsValue(cx, scope, element));
         }

         return cx.newArray(scope, values.toArray());
      }

      if (value.getClass().isArray()) {
         int length = Array.getLength(value);
         Object[] values = new Object[length];
         for (int i = 0; i < length; i++) {
            values[i] = toJsValue(cx, scope, Array.get(value, i));
         }

         return cx.newArray(scope, values);
      }

      if (value instanceof Number || value instanceof Boolean || value instanceof CharSequence) {
         return value;
      }

      return String.valueOf(value);
   }

   private FlagResult convertFlagResult(ScriptCheckDefinition definition, Object result) {
      if (result == null || result == Undefined.instance || result == Scriptable.NOT_FOUND) {
         return null;
      }

      if (result instanceof Boolean) {
         return (Boolean)result ? new FlagResult("script triggered", definition.weight) : null;
      }

      if (result instanceof CharSequence) {
         return new FlagResult(truncate(result.toString()), definition.weight);
      }

      if (result instanceof Scriptable object) {
         Object flag = getProperty(object, "flag");
         if (flag instanceof Boolean && !(Boolean)flag) {
            return null;
         }

         Object detailValue = getProperty(object, "detail");
         String detail = detailValue == null || detailValue == Undefined.instance || detailValue == Scriptable.NOT_FOUND
            ? "script triggered"
            : truncate(String.valueOf(detailValue));
         int weight = definition.weight;
         Object weightValue = getProperty(object, "weight");
         if (weightValue instanceof Number) {
            weight = clampInt((int)Math.round(((Number)weightValue).doubleValue()), 1, 10);
         }

         return new FlagResult(detail, weight);
      }

      return null;
   }

   private static String truncate(String detail) {
      if (detail == null || detail.isBlank()) {
         return "script triggered";
      }

      String clean = detail.replace('\n', ' ').replace('\r', ' ');
      return clean.length() > MAX_DETAIL_LENGTH ? clean.substring(0, MAX_DETAIL_LENGTH) : clean;
   }

   private void failCheck(ScriptCheckDefinition definition, Throwable error) {
      this.failCheck(definition, describe(error));
   }

   private void failCheck(ScriptCheckDefinition definition, String message) {
      this.warn("Script check '" + definition.name + "' (" + definition.origin + ") failed: " + message);
      definition.errors++;
      if (definition.errors >= MAX_SCRIPT_ERRORS) {
         definition.enabled = false;
         this.warn("Script check '" + definition.name + "' disabled after " + MAX_SCRIPT_ERRORS + " errors");
      }
   }

   private void failAlgorithm(ScriptAlgorithmDefinition definition, String message) {
      this.warn("Script algorithm '" + definition.id + "' (" + definition.origin + ") failed: " + message);
      definition.errors++;
      if (definition.errors >= MAX_SCRIPT_ERRORS) {
         definition.enabled = false;
         this.warn("Script algorithm '" + definition.id + "' disabled after " + MAX_SCRIPT_ERRORS + " errors");
      }
   }

   public synchronized void clearPlayer(UUID playerId) {
      if (playerId == null) {
         return;
      }

      for (ScriptCheckDefinition definition : this.checks.values()) {
         definition.states.remove(playerId);
      }
   }

   public synchronized void clear() {
      this.checks.clear();
      this.algorithms.clear();
   }

   public synchronized List<ScriptCheckDefinition> checks() {
      return new ArrayList<>(this.checks.values());
   }

   public synchronized List<ScriptAlgorithmDefinition> algorithms() {
      return new ArrayList<>(this.algorithms.values());
   }

   public synchronized ScriptCheckDefinition check(String name) {
      return name == null ? null : this.checks.get(name.toLowerCase(Locale.ROOT));
   }

   private void warn(String message) {
      this.warnings.accept(message);
   }

   static String stringProperty(Scriptable object, String name) {
      Object value = getProperty(object, name);
      if (value == null || value == Undefined.instance || value == Scriptable.NOT_FOUND) {
         return null;
      }

      String text = String.valueOf(value);
      return text.isBlank() ? null : text;
   }

   static double numberProperty(Scriptable object, String name, double fallback) {
      Object value = getProperty(object, name);
      if (value instanceof Number number) {
         double result = number.doubleValue();
         return Double.isFinite(result) ? result : fallback;
      }

      return fallback;
   }

   static boolean booleanProperty(Scriptable object, String name, boolean fallback) {
      Object value = getProperty(object, name);
      if (value instanceof Boolean bool) {
         return bool;
      }

      return fallback;
   }

   static Object getProperty(Scriptable object, String name) {
      Object value = ScriptableObject.getProperty(object, name);
      if (value == Scriptable.NOT_FOUND || value == null || value == Undefined.instance) {
         return null;
      }

      return value;
   }

   static Scriptable objectArg(Object[] args, int index) {
      return args != null && args.length > index && args[index] instanceof Scriptable ? (Scriptable)args[index] : null;
   }

   static double numberArg(Object[] args, int index, double fallback) {
      return args != null && args.length > index && args[index] instanceof Number ? ((Number)args[index]).doubleValue() : fallback;
   }

   static String stringArg(Object[] args, int index) {
      if (args == null || args.length <= index || args[index] == null || args[index] == Undefined.instance) {
         return null;
      }

      return String.valueOf(args[index]);
   }

   private static int clampInt(int value, int min, int max) {
      return Math.max(min, Math.min(max, value));
   }

   private static String describe(Throwable error) {
      if (error == null) {
         return "unknown error";
      }

      String message = error.getMessage();
      return error.getClass().getSimpleName() + (message == null || message.isBlank() ? "" : ": " + message);
   }

   public record FlagResult(String detail, int weight) {
   }

   private static final class SandboxContextFactory extends ContextFactory {
      private final ThreadLocal<Long> deadline = new ThreadLocal<>();

      @Override
      protected Context makeContext() {
         Context cx = super.makeContext();
         cx.setLanguageVersion(Context.VERSION_ES6);
         cx.setOptimizationLevel(-1);
         cx.setInstructionObserverThreshold(10_000);
         cx.setMaximumInterpreterStackDepth(128);
         cx.setClassShutter(className -> false);
         return cx;
      }

      @Override
      protected void observeInstructionCount(Context cx, int instructionCount) {
         Long end = this.deadline.get();
         if (end != null && System.nanoTime() > end) {
            throw new Error("script execution time limit exceeded");
         }
      }

      void begin() {
         this.deadline.set(System.nanoTime() + EXECUTION_LIMIT_NANOS);
      }

      void end() {
         this.deadline.remove();
      }
   }
}
