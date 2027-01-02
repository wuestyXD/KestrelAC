package dev.kestrel.scripts;

import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;

final class ScriptAlgorithmDefinition {
   final String id;
   final Function score;
   final Scriptable scope;
   final String origin;
   boolean enabled = true;
   int errors;

   ScriptAlgorithmDefinition(String id, Function score, Scriptable scope, String origin) {
      this.id = id;
      this.score = score;
      this.scope = scope;
      this.origin = origin;
   }
}
