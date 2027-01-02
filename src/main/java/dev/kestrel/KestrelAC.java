package dev.kestrel;

import dev.kestrel.api.ExtensionManager;
import dev.kestrel.checks.combat.AntiKnockbackCheck;
import dev.kestrel.checks.combat.AutoArmorCheck;
import dev.kestrel.checks.combat.FastBowCheck;
import dev.kestrel.checks.movement.NoFallCheck;
import dev.kestrel.checks.player.FastBreakCheck;
import dev.kestrel.checks.player.FastPlaceCheck;
import dev.kestrel.checks.player.InventoryMoveCheck;
import dev.kestrel.checks.player.RegenCheck;
import dev.kestrel.commands.KestrelCommand;
import dev.kestrel.listeners.MovementExemptionListener;
import dev.kestrel.config.KestrelConfig;
import dev.kestrel.data.PlayerData;
import dev.kestrel.data.PlayerDataManager;
import dev.kestrel.ml.LearningEngine;
import dev.kestrel.ml.ModelGateway;
import dev.kestrel.ml.SessionLearningEngine;
import dev.kestrel.ml.CombatEngine;
import dev.kestrel.ml.SessionFeatures;
import dev.kestrel.network.AntiEspManager;
import dev.kestrel.network.FreecamCaveManager;
import dev.kestrel.network.WallVisibilityManager;
import dev.kestrel.packet.PacketManager;
import dev.kestrel.packet.SwingTracker;
import dev.kestrel.punishment.PunishmentManager;
import dev.kestrel.scripts.ScriptManager;
import dev.kestrel.utils.AlertManager;
import java.io.File;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public class KestrelAC extends JavaPlugin {
   private static KestrelAC instance;
   private KestrelConfig kestrelConfig;
   private PlayerDataManager playerDataManager;
   private CombatEngine combatEngine;
   private SessionLearningEngine learningEngine;
   private ModelGateway modelGateway;
   private ExtensionManager extensionManager;
   private AlertManager alertManager;
   private PunishmentManager punishmentManager;
   private PacketManager packetManager;
   private ScriptManager scriptManager;
   private WallVisibilityManager wallVisibilityManager;
   private AntiEspManager antiEspManager;
   private FreecamCaveManager freecamCaveManager;

   public void onEnable() {
      instance = this;
      String ver = this.getDescription().getVersion();
      this.getLogger().info("KestrelAC " + ver);
      this.saveDefaultConfig();
      this.saveSubConfig("algorithms.yml");
      this.saveSubConfig("punishments.yml");
      this.kestrelConfig = new KestrelConfig(this);
      for (String warning : this.kestrelConfig.validate()) {
         this.getLogger().warning("[Config] " + warning);
      }
      this.playerDataManager = new PlayerDataManager(this);
      this.alertManager = new AlertManager(this);
      this.punishmentManager = new PunishmentManager(this);
      File modelDir = this.ensureDataDirectory("engine");
      this.combatEngine = new CombatEngine(this, modelDir);

      try {
         this.combatEngine.initialize();
         this.getLogger().info("[Kestrel] Engine ready");
      } catch (Exception e) {
         this.getLogger().severe("[Kestrel] Init failed: " + e.getMessage());
      }

      String mode = this.kestrelConfig.getAnticheatMode();
      if (this.kestrelConfig.isLearningEnabled()) {
         int maxSamples = (int)Math.max(1000.0, this.kestrelConfig.getLearningMemoryLimitMb() * 1024.0 * 1024.0 / SessionFeatures.bytesPerSample());
         File learningDir = this.ensureDataDirectory("learning");
         this.learningEngine = new SessionLearningEngine(this, new File(learningDir, "sessions.dat"), maxSamples);
         this.getLogger().info("[Learning] Mode " + mode + " | sessions " + this.learningEngine.totalSessions() + " | memory " + this.learningEngine.memoryMb() + " MB / limit " + this.learningEngine.memoryLimitMb() + " MB");
      } else {
         this.getLogger().info("[Learning] Mode CHECKS. Self-learning disabled");
      }

      this.modelGateway = new ModelGateway(this);
      this.extensionManager = new ExtensionManager(this);
      this.extensionManager.load();
      this.scriptManager = new ScriptManager(this);
      this.scriptManager.reload();

      Plugin protocolLib = Bukkit.getPluginManager().getPlugin("ProtocolLib");
      if (protocolLib != null && protocolLib.isEnabled()) {
         this.packetManager = new PacketManager(this);
      } else {
         this.getLogger().severe("ProtocolLib not found; packet checks are disabled.");
      }

      this.wallVisibilityManager = new WallVisibilityManager(this);
      this.wallVisibilityManager.start();
      this.antiEspManager = new AntiEspManager(this);
      this.antiEspManager.start();
      this.freecamCaveManager = new FreecamCaveManager(this);
      this.freecamCaveManager.start();

      Bukkit.getPluginManager().registerEvents(new MovementExemptionListener(this), this);
      Bukkit.getPluginManager().registerEvents(new SwingTracker(this), this);
      Bukkit.getPluginManager().registerEvents(new AntiKnockbackCheck(this), this);
      new RegenCheck(this);
      new AutoArmorCheck(this);
      new FastBreakCheck(this);
      new FastPlaceCheck(this);
      PluginCommand cmd = this.getCommand("kestrel");
      if (cmd != null) {
         KestrelCommand nacCmd = new KestrelCommand(this);
         cmd.setExecutor(nacCmd);
         cmd.setTabCompleter(nacCmd);
      }

      int saveTicks = this.kestrelConfig.getEngineSaveInterval() * 60 * 20;
      Bukkit.getScheduler().runTaskTimerAsynchronously(this, () -> {
         try {
            if (this.combatEngine != null) {
               this.combatEngine.saveModel();
            }
         } catch (Exception e) {
            this.getLogger().warning("[Kestrel] Save failed: " + e.getMessage());
         }

         try {
            if (this.learningEngine != null) {
               this.learningEngine.save(new File(this.getDataFolder(), "learning/sessions.dat"));
            }
         } catch (Exception e) {
            this.getLogger().warning("[Learning] Save failed: " + e.getMessage());
         }
      }, saveTicks, saveTicks);
      Bukkit.getScheduler().runTaskTimer(this, () -> {
         for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerData data = this.playerDataManager.get(player.getUniqueId());
            if (data != null && !data.isFlagged() && !player.isFlying() && !player.isGliding() && player.isOnGround()) {
               data.setSafeLocation(player.getLocation());
            }
         }
      }, 20L, 20L);
      if (this.kestrelConfig.isViolationDecayEnabled()) {
         int decayTicks = Math.max(1, this.kestrelConfig.getViolationDecayIntervalSeconds()) * 20;
         double amount = this.kestrelConfig.getViolationDecayAmount();
         Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
               PlayerData data = this.playerDataManager.get(player.getUniqueId());
               if (data != null && !data.isFlagged()) {
                  for (String check : data.getAllViolations().keySet()) {
                     double decay = this.kestrelConfig.getCheckDecay(check);
                     data.decayViolation(check, decay > 0.0 ? decay : amount);
                  }

                  if (data.getWatchLevel() > 0.0) {
                     data.decayWatch(1.0);
                  }
               }
            }
         }, decayTicks, decayTicks);
      }

      this.getLogger()
         .info("Enabled in " + Bukkit.getWorlds().size() + " world(s). Checks: " + (19 + (extensionManager == null ? 0 : extensionManager.loadedCheckNames().size())) + " | Threads: " + Runtime.getRuntime().availableProcessors());
   }

   public void onDisable() {
      for (Player player : Bukkit.getOnlinePlayers()) {
         PlayerData data = this.playerDataManager == null ? null : this.playerDataManager.get(player.getUniqueId());
         if (data != null) {
            data.finishPrediction();
         }
      }

      if (this.punishmentManager != null) {
         this.punishmentManager.shutdown();
      }

      if (this.scriptManager != null) {
         this.scriptManager.shutdown();
      }

      if (this.packetManager != null) {
         this.packetManager.shutdown();
      }

      if (this.extensionManager != null) {
         this.extensionManager.unload();
      }

      if (this.wallVisibilityManager != null) {
         this.wallVisibilityManager.stop();
      }

      if (this.freecamCaveManager != null) {
         this.freecamCaveManager.stop();
      }

      if (this.antiEspManager != null) {
         this.antiEspManager.stop();
      }

      if (this.combatEngine != null) {
         try {
            this.combatEngine.saveModel();
         } catch (Exception e) {
            this.getLogger().warning("[Kestrel] Save failed on disable: " + e.getMessage());
         }
      }

      if (this.learningEngine != null) {
         try {
            this.learningEngine.save(new File(this.getDataFolder(), "learning/sessions.dat"));
         } catch (Exception var3) {
         }
      }

      if (this.playerDataManager != null) {
         this.playerDataManager.saveAll();
      }

      this.getLogger().info("KestrelAC disabled");
   }

   public static KestrelAC getInstance() {
      return instance;
   }

   public KestrelConfig getKestrelConfig() {
      return this.kestrelConfig;
   }

   public PlayerDataManager getPlayerDataManager() {
      return this.playerDataManager;
   }

   public CombatEngine getCombatEngine() {
      return this.combatEngine;
   }

   public SessionLearningEngine getLearningEngine() {
      return this.learningEngine;
   }

   public SessionLearningEngine getSessionLearningEngine() {
      return this.learningEngine;
   }

   public ModelGateway getModelGateway() {
      return this.modelGateway;
   }

   public ExtensionManager getExtensionManager() {
      return this.extensionManager;
   }

   public AlertManager getAlertManager() {
      return this.alertManager;
   }

   public PunishmentManager getPunishmentManager() {
      return this.punishmentManager;
   }

   private File ensureDataDirectory(String name) {
      File dir = new File(this.getDataFolder(), name);
      if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
         this.getLogger().severe("[Kestrel] Cannot create directory " + dir.getPath());
      }

      return dir;
   }

   private void saveSubConfig(String name) {
      File file = new File(this.getDataFolder(), name);
      if (!file.exists()) {
         this.saveResource(name, false);
      }
   }

   public AntiEspManager getAntiEspManager() {
      return this.antiEspManager;
   }

   public FreecamCaveManager getFreecamCaveManager() {
      return this.freecamCaveManager;
   }

   public PacketManager getPacketManager() {
      return this.packetManager;
   }

   public ScriptManager getScriptManager() {
      return this.scriptManager;
   }
}
