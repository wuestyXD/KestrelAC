package dev.kestrel.utils;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class AlertRegistry {
   private final Set<UUID> receivers = new HashSet<>();

   public void enable(UUID uuid) {
      if (uuid != null) {
         this.receivers.add(uuid);
      }
   }

   public void disable(UUID uuid) {
      if (uuid != null) {
         this.receivers.remove(uuid);
      }
   }

   public boolean isEnabled(UUID uuid) {
      return uuid != null && this.receivers.contains(uuid);
   }

   public boolean toggle(UUID uuid) {
      if (this.isEnabled(uuid)) {
         this.disable(uuid);
         return false;
      }

      this.enable(uuid);
      return true;
   }
}
