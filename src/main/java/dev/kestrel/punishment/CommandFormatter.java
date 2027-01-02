package dev.kestrel.punishment;

public final class CommandFormatter {
   private CommandFormatter() {
   }

   public static String format(String template, String playerName, String check, String duration) {
      if (template == null) {
         return "";
      }

      String safeCheck = check == null || check.isBlank() ? "Unknown" : check;
      return template
         .replace("{player}", playerName == null ? "" : playerName)
         .replace("{check}", safeCheck)
         .replace("{reason}", safeCheck)
         .replace("{duration}", duration == null ? "" : duration)
         .trim();
   }
}
