package dev.kestrel.ml;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;

public final class LocalModelProvider implements ModelProvider {
   private final KestrelAC plugin;

   public LocalModelProvider(KestrelAC plugin) {
      this.plugin = plugin;
   }

   @Override
   public String name() {
      return "local";
   }

   @Override
   public double predictCheatProbability(PlayerData data) {
      LearningEngine learning = this.plugin.getLearningEngine();
      if (learning != null && learning.isTrusted()) {
         return learning.predict(data);
      }

      return 0.5;
   }
}
