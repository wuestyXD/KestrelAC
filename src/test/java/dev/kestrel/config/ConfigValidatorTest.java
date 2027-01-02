package dev.kestrel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ConfigValidatorTest {
   @Test
   void validConfigurationProducesNoWarnings() {
      List<String> warnings = ConfigValidator.validateAlgorithms("HYBRID", 1024, 100, 2000, "local", "", 80.0, List.of("gaussian"));
      assertTrue(warnings.isEmpty(), warnings.toString());
   }

   @Test
   void reportsInvalidValues() {
      List<String> warnings = ConfigValidator.validateAlgorithms("FAST", 0, -1, 50, "api", " ", 0.0, List.of());
      assertEquals(7, warnings.size(), warnings.toString());
      assertTrue(warnings.stream().anyMatch(w -> w.contains("engine.mode")));
      assertTrue(warnings.stream().anyMatch(w -> w.contains("memory-limit-mb must be at least")));
      assertTrue(warnings.stream().anyMatch(w -> w.contains("min-samples")));
      assertTrue(warnings.stream().anyMatch(w -> w.contains("timeout-ms")));
      assertTrue(warnings.stream().anyMatch(w -> w.contains("engine.api.url is empty")));
      assertTrue(warnings.stream().anyMatch(w -> w.contains("flag-threshold")));
      assertTrue(warnings.stream().anyMatch(w -> w.contains("engine.algorithms is empty")));
   }

   @Test
   void reportsMemoryAboveCapAndAcceptsAliases() {
      List<String> warnings = ConfigValidator.validateAlgorithms("self", 2048, 0, 100, "remote", "https://example.invalid/model", 80.0, List.of("gaussian"));
      assertEquals(1, warnings.size(), warnings.toString());
      assertTrue(warnings.get(0).contains("above 1024 MB"));
      assertFalse(ConfigValidator.validateAlgorithms(null, 512, 0, 100, "local", null, 1.0, List.of("gaussian")).isEmpty());
   }
}
