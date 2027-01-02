package dev.kestrel.scripts;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;

final class ScriptCheckDefinition {
   final String name;
   final String type;
   final List<String> triggers;
   final int weight;
   final double threshold;
   final double cooldownMs;
   final Function handler;
   final Scriptable scope;
   final String origin;
   final Map<UUID, Object> states = new HashMap<>();
   boolean enabled = true;
   int errors;

   ScriptCheckDefinition(
      String name,
      String type,
      List<String> triggers,
      int weight,
      double threshold,
      double cooldownMs,
      Function handler,
      Scriptable scope,
      String origin
   ) {
      this.name = name;
      this.type = type;
      this.triggers = triggers;
      this.weight = weight;
      this.threshold = threshold;
      this.cooldownMs = cooldownMs;
      this.handler = handler;
      this.scope = scope;
      this.origin = origin;
   }
}
