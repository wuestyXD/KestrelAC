package dev.kestrel.ml;

import dev.kestrel.data.PlayerData;

public interface ModelProvider {
   String name();

   double predictCheatProbability(PlayerData data);
}
