package dev.kestrel.ml;

public final class LearningBalance {
   private LearningBalance() {
   }

   /**
    * Keeps automatic legit sessions within a sane multiple of labeled cheat sessions so the
    * training set does not collapse into one class on low-cheat servers.
    */
   public static boolean shouldAutoTrainLegit(int legitSessions, int cheatSessions) {
      return legitSessions <= Math.max(0, cheatSessions) * 2 + 20;
   }
}
