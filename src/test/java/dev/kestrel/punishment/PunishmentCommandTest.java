package dev.kestrel.punishment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PunishmentCommandTest {
   @Test
   void formatCommandReplacesPlaceholders() {
      assertEquals(
         "litebans:ban Steve 30d Reach",
         CommandFormatter.format("litebans:ban {player} {duration} {reason}", "Steve", "Reach", "30d")
      );
      assertEquals(
         "kick Steve KestrelAC: KillAura",
         CommandFormatter.format("kick {player} KestrelAC: {check}", "Steve", "KillAura", "30d")
      );
      assertEquals("kick Steve KestrelAC: Unknown", CommandFormatter.format("kick {player} KestrelAC: {check}", "Steve", " ", "30d"));
      assertEquals("", CommandFormatter.format(null, "Steve", "Speed", "30d"));
   }
}
