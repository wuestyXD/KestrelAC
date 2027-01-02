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

   @Override
   public org.bukkit.entity.Pose getPose() {
      return org.bukkit.entity.Pose.STANDING;
   }

   @Override
   public double getWidth() {
      return 0.6;
   }

   @Override
   public double getHeight() {
      return 1.8;
   }
}
