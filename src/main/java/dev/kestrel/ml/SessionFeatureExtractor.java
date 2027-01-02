package dev.kestrel.ml;

import dev.kestrel.data.PlayerData;

public final class SessionFeatureExtractor {
   public static final int FEATURE_COUNT = SessionFeatures.FEATURE_COUNT;

   private SessionFeatureExtractor() {
   }

   public static double[] extract(PlayerData data) {
      return SessionFeatures.extract(data);
   }

   public static double[] extractFeatures(PlayerData data) {
      return SessionFeatures.extract(data);
   }

   public static double bytesPerSample() {
      return SessionFeatures.bytesPerSample();
   }
}
