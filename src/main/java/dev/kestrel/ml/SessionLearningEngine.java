package dev.kestrel.ml;

import dev.kestrel.KestrelAC;
import java.io.File;

public final class SessionLearningEngine extends LearningEngine {
   public SessionLearningEngine(KestrelAC plugin, File file, int maxSamples) {
      super(plugin, file, maxSamples);
   }

   public SessionLearningEngine(File file, int maxSamples) {
      super(file, maxSamples);
   }
}
