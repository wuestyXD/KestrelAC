package dev.kestrel.punishment;

import java.util.Locale;

public final class DurationParser {
   private DurationParser() {
   }

   public static long parseMillis(String input) {
      if (input == null || input.isBlank()) {
         return -1L;
      }

      String value = input.trim().toLowerCase(Locale.ROOT);
      if (value.equals("permanent") || value.equals("forever") || value.equals("perm")) {
         return 0L;
      }

      try {
         if (value.endsWith("w")) {
            return Long.parseLong(value.substring(0, value.length() - 1)) * 7L * 24L * 60L * 60L * 1000L;
         }

         if (value.endsWith("d")) {
            return Long.parseLong(value.substring(0, value.length() - 1)) * 24L * 60L * 60L * 1000L;
         }

         if (value.endsWith("h")) {
            return Long.parseLong(value.substring(0, value.length() - 1)) * 60L * 60L * 1000L;
         }

         if (value.endsWith("m")) {
            return Long.parseLong(value.substring(0, value.length() - 1)) * 60L * 1000L;
         }

         if (value.endsWith("s")) {
            return Long.parseLong(value.substring(0, value.length() - 1)) * 1000L;
         }

         return Long.parseLong(value) * 1000L;
      } catch (NumberFormatException exception) {
         return -1L;
      }
   }

   public static String format(long millis) {
      if (millis <= 0L) {
         return "permanent";
      }

      long seconds = millis / 1000L;
      long days = seconds / 86400L;
      seconds %= 86400L;
      long hours = seconds / 3600L;
      seconds %= 3600L;
      long minutes = seconds / 60L;
      seconds %= 60L;

      StringBuilder builder = new StringBuilder();
      if (days > 0L) {
         builder.append(days).append("d ");
      }

      if (hours > 0L) {
         builder.append(hours).append("h ");
      }

      if (minutes > 0L) {
         builder.append(minutes).append("m ");
      }

      if (seconds > 0L || builder.length() == 0) {
         builder.append(seconds).append("s");
      }

      return builder.toString().trim();
   }
}