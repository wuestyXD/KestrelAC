package dev.kestrel.ml;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public final class RemoteModelProvider implements ModelProvider {
   private final KestrelAC plugin;
   private final HttpClient client;

   public RemoteModelProvider(KestrelAC plugin) {
      this.plugin = plugin;
      this.client = HttpClient.newBuilder()
         .connectTimeout(Duration.ofMillis(Math.max(100, this.plugin.getKestrelConfig().getModelApiTimeoutMs())))
         .build();
   }

   @Override
   public String name() {
      return "api";
   }

   @Override
   public double predictCheatProbability(PlayerData data) {
      return this.predictCheatProbability(SessionFeatures.extract(data));
   }

   public double predictCheatProbability(double[] features) {
      String url = this.plugin.getKestrelConfig().getModelApiUrl();
      if (url == null || url.isBlank()) {
         throw new IllegalStateException("model api url is empty");
      }

      StringBuilder json = new StringBuilder("{\"features\":[");
      for (int i = 0; i < features.length; i++) {
         if (i > 0) {
            json.append(',');
         }
         json.append(features[i]);
      }
      json.append("]}");

      HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
         .timeout(Duration.ofMillis(Math.max(100, this.plugin.getKestrelConfig().getModelApiTimeoutMs())))
         .header("Content-Type", "application/json")
         .POST(HttpRequest.BodyPublishers.ofString(json.toString()));
      String key = this.plugin.getKestrelConfig().getModelApiKey();
      if (key != null && !key.isBlank()) {
         builder.header("Authorization", "Bearer " + key);
      }

      String model = this.plugin.getKestrelConfig().getModelApiName();
      if (model != null && !model.isBlank()) {
         builder.header("X-Model", model);
      }

      try {
         HttpResponse<String> response = this.client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
         if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("model api status " + response.statusCode());
         }

         return parseProbability(response.body());
      } catch (Exception exception) {
         throw new RuntimeException(exception);
      }
   }

   private static double parseProbability(String body) {
      if (body == null) {
         throw new IllegalStateException("empty model response");
      }

      String trimmed = body.trim();
      if (trimmed.startsWith("{")) {
         for (String key : new String[]{"cheatProbability", "cheat_probability", "probability", "score", "prediction"}) {
            double value = findNumber(trimmed, key);
            if (!Double.isNaN(value)) {
               return Math.max(0.0, Math.min(1.0, value));
            }
         }
      }

      try {
         double parsed = Double.parseDouble(trimmed);
         if (!Double.isFinite(parsed)) {
            throw new IllegalStateException("model response is not finite");
         }

         return Math.max(0.0, Math.min(1.0, parsed));
      } catch (NumberFormatException exception) {
         throw new IllegalStateException("cannot parse model response: " + body);
      }
   }

   private static double findNumber(String json, String key) {
      int index = json.indexOf('"' + key + '"');
      if (index < 0) {
         return Double.NaN;
      }

      int colon = json.indexOf(':', index);
      if (colon < 0) {
         return Double.NaN;
      }

      int start = colon + 1;
      while (start < json.length() && (json.charAt(start) == ' ' || json.charAt(start) == '\t')) {
         start++;
      }

      int end = start;
      while (end < json.length() && (Character.isDigit(json.charAt(end)) || json.charAt(end) == '.' || json.charAt(end) == '-' || json.charAt(end) == '+' || json.charAt(end) == 'e' || json.charAt(end) == 'E')) {
         end++;
      }

      if (end <= start) {
         return Double.NaN;
      }

      try {
         double parsed = Double.parseDouble(json.substring(start, end));
         return Double.isFinite(parsed) ? parsed : Double.NaN;
      } catch (NumberFormatException exception) {
         return Double.NaN;
      }
   }
}
