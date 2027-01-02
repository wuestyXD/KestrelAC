package dev.kestrel.ml;

public class PredictionResult {
   private final boolean cheating;
   private final double confidence;
   private final String reason;

   public PredictionResult(boolean cheating, double confidence, String reason) {
      this.cheating = cheating;
      this.confidence = confidence;
      this.reason = reason;
   }

   public boolean isCheating() {
      return this.cheating;
   }

   public double getConfidence() {
      return this.confidence;
   }

   public String getReason() {
      return this.reason;
   }

   @Override
   public String toString() {
      return String.format("PredictionResult{cheating=%b, confidence=%.3f, reason='%s'}", this.cheating, this.confidence, this.reason);
   }
}
