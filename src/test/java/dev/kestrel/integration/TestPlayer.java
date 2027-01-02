package dev.kestrel.integration;

import be.seeseemelk.mockbukkit.ServerMock;
import be.seeseemelk.mockbukkit.entity.PlayerMock;

final class TestPlayer extends PlayerMock {
   TestPlayer(ServerMock server, String name) {
      super(server, name);
   }

   @Override
   public boolean isOnGround() {
      return true;
   }
}
