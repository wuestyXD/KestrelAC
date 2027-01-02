package dev.kestrel.utils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class AlertRegistryTest {
   @Test
   void toggleDisablesAndEnablesReceiver() {
      UUID uuid = UUID.randomUUID();
      AlertRegistry registry = new AlertRegistry();
      assertFalse(registry.isEnabled(uuid));
      assertTrue(registry.toggle(uuid));
      assertTrue(registry.isEnabled(uuid));
      assertFalse(registry.toggle(uuid));
      assertFalse(registry.isEnabled(uuid));
   }

   @Test
   void disableAndNullIdsAreSafe() {
      UUID uuid = UUID.randomUUID();
      AlertRegistry registry = new AlertRegistry();
      registry.enable(uuid);
      registry.disable(uuid);
      assertFalse(registry.isEnabled(uuid));
      assertFalse(registry.isEnabled(null));
      registry.disable(null);
      registry.enable(null);
   }
}
