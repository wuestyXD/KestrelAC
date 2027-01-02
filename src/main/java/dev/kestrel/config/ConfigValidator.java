package dev.kestrel.config;

import java.util.ArrayList;
import java.util.List;

public final class ConfigValidator {
   private ConfigValidator() {
   }

   public static List<String> validateAlgorithms(
      String mode,
      int memoryLimitMb,
      int minSamples,
      int apiTimeoutMs,
      String provider,
      String apiUrl,
      double flagThreshold,
      List<String> algorithms
   ) {
      List<String> warnings = new ArrayList<>();
      if (!isKnownMode(mode)) {
         warnings.add("algorithms.yml: engine.mode has unknown value '" + mode + "', expected CHECKS, LEARNING or HYBRID");
      }

      if (memoryLimitMb < 1) {
         warnings.add("algorithms.yml: engine.memory-limit-mb must be at least 1 MB");
      } else if (memoryLimitMb > 1024) {
         warnings.add("algorithms.yml: engine.memory-limit-mb is above 1024 MB and may cause high memory usage");
      }

      if (minSamples < 0) {
         warnings.add("algorithms.yml: engine.min-samples must not be negative");
      }

      if (apiTimeoutMs < 100) {
         warnings.add("algorithms.yml: engine.api.timeout-ms should be at least 100 ms");
      }

      String normalizedProvider = provider == null ? "" : provider.toLowerCase(java.util.Locale.ROOT);
      String normalizedUrl = apiUrl == null ? "" : apiUrl.trim();
      if ((normalizedProvider.equals("api") || normalizedProvider.equals("remote") || normalizedProvider.equals("http")) && normalizedUrl.isEmpty()) {
         warnings.add("algorithms.yml: engine.provider is '" + normalizedProvider + "' but engine.api.url is empty");
      }

      if (flagThreshold <= 0.0) {
         warnings.add("algorithms.yml: engine.flag-threshold must be greater than 0");
      }

      if (algorithms == null || algorithms.isEmpty()) {
         warnings.add("algorithms.yml: engine.algorithms is empty; falling back to gaussian");
      }

      return warnings;
   }

   private static boolean isKnownMode(String mode) {
      if (mode == null) {
         return false;
      }

      return switch (mode.toUpperCase(java.util.Locale.ROOT)) {
         case "CHECKS", "SIMPLE", "BASIC", "OFF", "LEARNING", "SELF", "SELF_LEARNING", "HYBRID" -> true;
         default -> false;
      };
   }
}
