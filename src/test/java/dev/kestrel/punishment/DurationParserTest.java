package dev.kestrel.punishment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DurationParserTest {
   @Test
   void parsesCommonDurations() {
      assertEquals(0L, DurationParser.parseMillis("permanent"));
      assertEquals(300_000L, DurationParser.parseMillis("5m"));
      assertEquals(3_600_000L, DurationParser.parseMillis("1h"));
      assertEquals(86_400_000L, DurationParser.parseMillis("1d"));
      assertEquals(604_800_000L, DurationParser.parseMillis("1w"));
   }

   @Test
   void rejectsInvalidDurations() {
      assertEquals(-1L, DurationParser.parseMillis("abc"));
      assertEquals(-1L, DurationParser.parseMillis(""));
   }

   @Test
   void formatsDurations() {
      assertEquals("permanent", DurationParser.format(0L));
      assertEquals("1d", DurationParser.format(86_400_000L));
      assertEquals("1h", DurationParser.format(3_600_000L));
   }
}