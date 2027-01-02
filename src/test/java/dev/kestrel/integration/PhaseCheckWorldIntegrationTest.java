package dev.kestrel.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import dev.kestrel.KestrelAC;
import dev.kestrel.checks.movement.PhaseCheck;
import java.lang.reflect.Method;
import org.bukkit.Location;
import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PhaseCheckWorldIntegrationTest {
   private ServerMock server;
   private TestWorld world;
   private KestrelAC plugin;
   private TestPlayer player;

   @BeforeEach
   void setUp() {
      this.server = MockBukkit.mock();
      this.world = new TestWorld();
      this.server.addWorld(this.world);
      this.plugin = MockBukkit.load(KestrelAC.class);
      this.player = new TestPlayer(this.server, "walker");
      this.server.addPlayer(this.player);
      this.player.teleport(new Location(this.world, 0.5, 65.0, 0.5));
   }

   @AfterEach
   void tearDown() {
      MockBukkit.unmock();
   }

   @Test
   void detectsOccludingBlockInRealWorldHitbox() throws Exception {
      this.world.getBlockAt(0, 65, 0).setType(Material.STONE);
      PhaseCheck check = new PhaseCheck(this.plugin);
      Method method = PhaseCheck.class.getDeclaredMethod("solidBlockInHitbox", org.bukkit.entity.Player.class, Location.class);
      method.setAccessible(true);
      try {
         assertEquals("STONE", method.invoke(check, this.player, new Location(this.world, 0.5, 65.0, 0.5)));
         assertNull(method.invoke(check, this.player, new Location(this.world, 0.5, 65.0, 2.5)));
      } catch (Throwable throwable) {
         Throwable cause = throwable instanceof java.lang.reflect.InvocationTargetException ite ? ite.getTargetException() : throwable;
         cause.printStackTrace();
         throw new AssertionError(cause);
      }
   }
}
