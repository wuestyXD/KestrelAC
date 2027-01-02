package dev.kestrel.ml;

public final class LearningBalance {
   private LearningBalance() {
   }

   /**
    * Keeps automatic legit sessions within a sane multiple of labeled cheat sessions so the
    * training set does not collapse into one class on low-cheat servers. The initial buffer lets a
    * fresh server collect a real legit baseline before the first cheaters are confirmed; trust
    * still requires labeled cheat sessions as well.
    */
   public static boolean shouldAutoTrainLegit(int legitSessions, int cheatSessions) {
      return legitSessions <= Math.max(0, cheatSessions) * 2 + 100;
   }
}
