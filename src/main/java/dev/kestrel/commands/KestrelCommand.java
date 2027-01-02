package dev.kestrel.commands;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import dev.kestrel.network.AntiEspManager;
import dev.kestrel.scripts.ScriptManager;
import java.io.File;
import dev.kestrel.ml.LearningEngine;
import dev.kestrel.ml.ModelGateway;
import dev.kestrel.ml.CombatEngine;
import dev.kestrel.ml.PredictionResult;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class KestrelCommand implements CommandExecutor, TabCompleter {
   private static final String PREFIX = "§8[§7Kestrel§8]§r ";
   private final KestrelAC plugin;

   public KestrelCommand(KestrelAC plugin) {
      this.plugin = plugin;
   }

   public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
      if (!sender.hasPermission("kestrel.admin")) {
         sender.sendMessage(PREFIX + "§cNo permission.");
         return true;
      }

      if (args.length == 0) {
         this.sendHelp(sender);
         return true;
      }

      switch (args[0].toLowerCase()) {
         case "info" -> this.cmdInfo(sender);
         case "reload" -> this.cmdReload(sender);
         case "flags" -> this.cmdFlags(sender, args);
         case "whitelist" -> this.cmdWhitelist(sender, args);
         case "train" -> this.cmdTrain(sender, args);
         case "reset" -> this.cmdReset(sender, args);
         case "algorithms" -> this.cmdAlgorithms(sender);
         case "export" -> this.cmdExport(sender, args);
         case "model" -> this.cmdModel(sender, args);
         case "anti-esp" -> this.cmdAntiEsp(sender, args);
         case "debug" -> this.cmdDebug(sender, args);
         case "scripts" -> this.cmdScripts(sender);
         case "modules" -> this.cmdModules(sender);
         case "links" -> this.cmdLinks(sender);
         case "alerts" -> {
            if (sender instanceof Player player) {
               this.plugin.getAlertManager().toggleAlerts(player);
            }
         }
         default -> this.sendHelp(sender);
      }

      return true;
   }

   private void cmdInfo(CommandSender sender) {
      CombatEngine engine = this.plugin.getCombatEngine();
      sender.sendMessage(PREFIX + "§fKestrelAC " + this.plugin.getDescription().getVersion());
      sender.sendMessage("§7Players §f" + Bukkit.getOnlinePlayers().size() + " §8· §7Tracked §f" + this.plugin.getPlayerDataManager().getAll().size());
      sender.sendMessage("§7Model samples §f" + engine.getTotalSamples() + " §8· §7batch accuracy §f" + this.accuracy(engine) + " §8· §7pending §f" + engine.getPendingSamples());
      sender.sendMessage("§7Trusted " + state(engine.isTrusted()));
      sender.sendMessage("§7Model file §fengine/model.dat §8· §7saved " + state(engine.isModelSaved()));
      LearningEngine learning = this.plugin.getLearningEngine();
      if (learning != null) {
         sender.sendMessage("§7Learning §fmode " + this.plugin.getKestrelConfig().getAnticheatMode() + " §8· §7cheat §f" + learning.cheatSessions() + " §8· §7legit §f" + learning.legitSessions());
         sender.sendMessage("§7Memory §f" + learning.memoryMb() + " / " + learning.memoryLimitMb() + " MB §8· §7trusted " + state(learning.isTrusted()) + " §8· §7baseline " + state(learning.isBaselineActive()));
      } else {
         sender.sendMessage("§7Learning §fdisabled");
      }

      ModelGateway model = this.plugin.getModelGateway();
      if (model != null) {
         sender.sendMessage("§7Provider §f" + model.providerName() + " §8· §7algorithms §f" + String.join(", ", model.enabledAlgorithmIds()));
      }

      ScriptManager scripts = this.plugin.getScriptManager();
      if (scripts != null) {
         sender.sendMessage("§7Scripts §fchecks " + scripts.scriptCheckCount() + " §8· §7algorithms §f" + scripts.scriptAlgorithmCount());
      }
   }

   private void cmdReload(CommandSender sender) {
      this.plugin.getKestrelConfig().reload();
      if (this.plugin.getScriptManager() != null) {
         this.plugin.getScriptManager().reload();
      }
      if (this.plugin.getExtensionManager() != null) {
         this.plugin.getExtensionManager().reload();
      }

      sender.sendMessage(PREFIX + "§aConfig, scripts and modules reloaded.");
   }

   private void cmdLinks(CommandSender sender) {
      sender.sendMessage(PREFIX + "§fLinks");
      sender.sendMessage("§7Modrinth §fhttps://modrinth.com/plugin/kestrelac");
      sender.sendMessage("§7Discord §fhttps://discord.gg/uzCAvUavCr");
   }

   private void cmdModules(CommandSender sender) {
      if (this.plugin.getExtensionManager() == null) {
         sender.sendMessage(PREFIX + "§cModules are disabled.");
         return;
      }

      var manager = this.plugin.getExtensionManager();
      var modules = manager.moduleNames();
      sender.sendMessage(PREFIX + "§fModules");
      if (modules.isEmpty()) {
         sender.sendMessage("§7Jars §fnone §8(place jars in plugins/KestrelAC/modules)");
      } else {
         for (var entry : manager.contents().entrySet()) {
            sender.sendMessage("§7" + entry.getKey() + " §f" + String.join(", ", entry.getValue()));
         }
      }

      sender.sendMessage("§7Algorithms §f" + (manager.loadedAlgorithmIds().isEmpty() ? "none" : String.join(", ", manager.loadedAlgorithmIds())));
      sender.sendMessage("§7Checks §f" + (manager.loadedCheckNames().isEmpty() ? "none" : String.join(", ", manager.loadedCheckNames())));
   }

   private void cmdScripts(CommandSender sender) {
      ScriptManager scripts = this.plugin.getScriptManager();
      if (scripts == null) {
         sender.sendMessage(PREFIX + "§cScripts are disabled.");
         return;
      }

      List<String> checks = scripts.scriptCheckNames();
      List<String> algorithms = scripts.scriptAlgorithmIds();
      sender.sendMessage(PREFIX + "§fScripts");
      sender.sendMessage("§7Checks §f" + (checks.isEmpty() ? "none" : String.join(", ", checks)));
      sender.sendMessage("§7Algorithms §f" + (algorithms.isEmpty() ? "none" : String.join(", ", algorithms)));
   }

   private void cmdFlags(CommandSender sender, String[] args) {
      if (args.length < 2) {
         sender.sendMessage(PREFIX + "§cUsage: §7/kestrel flags <player>");
         return;
      }

      Player target = Bukkit.getPlayer(args[1]);
      if (target == null) {
         sender.sendMessage(PREFIX + "§cPlayer not found: §7" + args[1]);
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(target);
      Map<String, Double> violations = data.getAllViolations();
      sender.sendMessage(PREFIX + "§f" + target.getName());
      if (violations.isEmpty()) {
         sender.sendMessage("§7No violations.");
      } else {
         violations.forEach((check, vl) -> sender.sendMessage("§7" + check + " §8· §7VL §f" + String.format("%.1f", vl)));
      }

      sender.sendMessage("§7Total VL §f" + String.format("%.1f", data.getTotalViolations()));
      sender.sendMessage("§7Watch §f" + String.format("%.1f", data.getWatchLevel()) + "§7/100");
      sender.sendMessage("§7Movement drops §f" + data.getMovementDrops() + " §8· §7debug " + toggle(data.isMovementDebug()));
      PredictionResult prediction = data.getLastPrediction();
      if (prediction == null) {
         sender.sendMessage("§7Kestrel §fnot analyzed yet");
      } else {
         sender.sendMessage(
            "§7Kestrel §fscore "
               + String.format("%.3f", prediction.getConfidence())
               + " §8· "
               + (prediction.isCheating() ? "§csuspicious" : "§aclean")
         );
      }
   }

   private void cmdWhitelist(CommandSender sender, String[] args) {
      if (args.length < 2) {
         sender.sendMessage(PREFIX + "§cUsage: §7/kestrel whitelist <player>");
         return;
      }

      Player target = Bukkit.getPlayer(args[1]);
      if (target == null) {
         sender.sendMessage(PREFIX + "§cPlayer not found: §7" + args[1]);
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(target);
      data.setWhitelisted(!data.isWhitelisted());
      sender.sendMessage(PREFIX + "§f" + target.getName() + " §7" + (data.isWhitelisted() ? "added to whitelist" : "removed from whitelist"));
   }

   private void cmdTrain(CommandSender sender, String[] args) {
      if (args.length < 3) {
         sender.sendMessage(PREFIX + "§cUsage: §7/kestrel train <cheat|legit> <player>");
         return;
      }

      String verdict = args[1].toLowerCase();
      Player target = Bukkit.getPlayer(args[2]);
      if (target == null) {
         sender.sendMessage(PREFIX + "§cPlayer not found: §7" + args[2]);
         return;
      }

      if (!this.plugin.getKestrelConfig().isLearnFromMistakes()) {
         sender.sendMessage(PREFIX + "§cTraining is disabled §7(engine.learn-from-mistakes: false)");
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(target);
      switch (verdict) {
         case "cheat" -> {
            data.setMarkedCheat(true);
            data.setMarkedLegit(false);
            this.trainAsync(data, true);
            sender.sendMessage(PREFIX + "§f" + target.getName() + " §7marked as §ccheat");
         }
         case "legit" -> {
            data.setMarkedLegit(true);
            data.setMarkedCheat(false);
            this.trainAsync(data, false);
            sender.sendMessage(PREFIX + "§f" + target.getName() + " §7marked as §alegit");
         }
         default -> sender.sendMessage(PREFIX + "§cInvalid verdict. §7Use cheat or legit.");
      }
   }

   private void trainAsync(PlayerData data, boolean cheat) {
      var combat = this.plugin.getCombatEngine();
      var learning = this.plugin.getLearningEngine();
      double[] combatFeatures = combat == null ? null : combat.snapshotFeatures(data);
      double[] sessionFeatures = learning == null ? null : dev.kestrel.ml.SessionFeatures.extract(data);
      Bukkit.getScheduler().runTaskAsynchronously(this.plugin, () -> {
         if (combatFeatures != null) {
            if (cheat) {
               combat.trainOnCheat(combatFeatures);
            } else {
               combat.trainOnLegit(combatFeatures);
            }
         }

         if (sessionFeatures != null) {
            learning.learnSnapshot(sessionFeatures, cheat);
         }
      });
   }

   private void cmdReset(CommandSender sender, String[] args) {
      if (args.length < 2 || !args[1].equalsIgnoreCase("learning")) {
         sender.sendMessage(PREFIX + "§cUsage: §7/kestrel reset learning");
         return;
      }

      LearningEngine learning = this.plugin.getLearningEngine();
      if (learning == null) {
         sender.sendMessage(PREFIX + "§cLearning is disabled.");
         return;
      }

      Bukkit.getScheduler().runTaskAsynchronously(this.plugin, () -> {
            learning.clear();
            try {
               learning.save(new File(this.plugin.getDataFolder(), "learning/sessions.dat"));
            } catch (Exception exception) {
               this.plugin.getLogger().warning("[Learning] Save reset failed: " + exception.getMessage());
            }
         });
      sender.sendMessage(PREFIX + "§aLearning data cleared.");
   }

   private void cmdAlgorithms(CommandSender sender) {
      ModelGateway model = this.plugin.getModelGateway();
      if (model == null) {
         sender.sendMessage(PREFIX + "§cModel gateway is disabled.");
         return;
      }

      sender.sendMessage("§7Registered §f" + String.join(", ", model.registeredAlgorithmIds()));
      sender.sendMessage("§7Enabled §f" + String.join(", ", model.enabledAlgorithmIds()));
   }

   private void cmdExport(CommandSender sender, String[] args) {
      if (args.length < 2 || !args[1].equalsIgnoreCase("csv")) {
         sender.sendMessage(PREFIX + "§cUsage: §7/kestrel export csv");
         return;
      }

      LearningEngine learning = this.plugin.getLearningEngine();
      if (learning == null) {
         sender.sendMessage(PREFIX + "§cLearning is disabled.");
         return;
      }

      File file = new File(this.plugin.getDataFolder(), "learning/export.csv");
      Bukkit.getScheduler().runTaskAsynchronously(this.plugin, () -> {
            try {
               learning.exportCsv(file);
               Bukkit.getScheduler().runTask(this.plugin, () -> sender.sendMessage(PREFIX + "§aExported to learning/export.csv."));
            } catch (Exception exception) {
               this.plugin.getLogger().warning("[Learning] Export failed: " + exception.getMessage());
               Bukkit.getScheduler().runTask(this.plugin, () -> sender.sendMessage(PREFIX + "§cExport failed: §7" + exception.getMessage()));
            }
         });
      sender.sendMessage(PREFIX + "§7Exporting learning data...");
   }

   private void cmdModel(CommandSender sender, String[] args) {
      if (args.length < 2) {
         sender.sendMessage(PREFIX + "§cUsage: §7/kestrel model <info|provider|test>");
         return;
      }

      String action = args[1].toLowerCase();
      if (action.equals("info")) {
         ModelGateway model = this.plugin.getModelGateway();
         if (model == null) {
            sender.sendMessage(PREFIX + "§cModel gateway is disabled.");
            return;
         }

         sender.sendMessage("§7Provider §f" + model.providerName());
         sender.sendMessage("§7Algorithms §f" + String.join(", ", model.enabledAlgorithmIds()));
         if (!this.plugin.getKestrelConfig().getModelApiUrl().isBlank()) {
            sender.sendMessage("§7API URL §f" + this.plugin.getKestrelConfig().getModelApiUrl());
         }

         return;
      }

      if (action.equals("provider")) {
         if (args.length < 3) {
            sender.sendMessage(PREFIX + "§cUsage: §7/kestrel model provider <local|api>");
            return;
         }

         String value = args[2].toLowerCase();
         if (!value.equals("local") && !value.equals("api") && !value.equals("remote") && !value.equals("http")) {
            sender.sendMessage(PREFIX + "§cInvalid provider. §7Use local, api, remote or http.");
            return;
         }

         this.plugin.getKestrelConfig().setModelProvider(value);
         this.plugin.getKestrelConfig().reload();
         sender.sendMessage(PREFIX + "§aProvider set to §f" + value + "§a.");
         for (String warning : this.plugin.getKestrelConfig().validate()) {
            sender.sendMessage(PREFIX + "§e" + warning);
         }

         return;
      }

      if (action.equals("test")) {
         if (args.length < 3) {
            sender.sendMessage(PREFIX + "§cUsage: §7/kestrel model test <player>");
            return;
         }

         Player target = Bukkit.getPlayer(args[2]);
         if (target == null) {
            sender.sendMessage(PREFIX + "§cPlayer not found: §7" + args[2]);
            return;
         }

         PlayerData data = this.plugin.getPlayerDataManager().get(target);
         ModelGateway model = this.plugin.getModelGateway();
         if (model == null) {
            sender.sendMessage(PREFIX + "§cModel gateway is disabled.");
            return;
         }

         Bukkit.getScheduler().runTaskAsynchronously(this.plugin, () -> {
               double probability = model.predictCheatProbability(data);
               Bukkit.getScheduler().runTask(this.plugin, () -> sender.sendMessage(PREFIX + "§f" + target.getName() + " §7cheat chance §f" + String.format("%.3f", probability)));
            });
         sender.sendMessage(PREFIX + "§7Testing model...");
         return;
      }

      sender.sendMessage(PREFIX + "§cUnknown model action. §7Use info, provider or test.");
   }

   private void cmdAntiEsp(CommandSender sender, String[] args) {
      AntiEspManager antiEsp = this.plugin.getAntiEspManager();
      if (antiEsp == null) {
         sender.sendMessage(PREFIX + "§cAnti-ESP is disabled.");
         return;
      }

      if (args.length < 2) {
         sender.sendMessage(PREFIX + "§cUsage: §7/kestrel anti-esp <info|refresh>");
         return;
      }

      String action = args[1].toLowerCase();
      if (action.equals("info")) {
         sender.sendMessage("§7Anti-ESP §fenabled " + state(this.plugin.getKestrelConfig().isAntiEspEnabled()));
         sender.sendMessage("§7Replacement §f" + this.plugin.getKestrelConfig().getAntiEspReplacement().name());
         sender.sendMessage("§7Viewers §f" + antiEsp.trackedViewerCount() + " §8· §7hidden blocks §f" + antiEsp.hiddenBlockCount());
         return;
      }

      if (action.equals("refresh")) {
         Bukkit.getScheduler().runTask(this.plugin, antiEsp::refresh);
         sender.sendMessage(PREFIX + "§aAnti-ESP refreshed.");
         return;
      }

      sender.sendMessage(PREFIX + "§cUnknown action. §7Use info or refresh.");
   }

   private void cmdDebug(CommandSender sender, String[] args) {
      if (args.length < 2) {
         sender.sendMessage(PREFIX + "§cUsage: §7/kestrel debug <player> [on|off]");
         return;
      }

      Player target = Bukkit.getPlayer(args[1]);
      if (target == null) {
         sender.sendMessage(PREFIX + "§cPlayer not found: §7" + args[1]);
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(target);
      boolean enabled = args.length >= 3 ? args[2].equalsIgnoreCase("on") : !data.isMovementDebug();
      data.setMovementDebug(enabled);
      sender.sendMessage(PREFIX + "§f" + target.getName() + " §7movement debug: " + toggle(enabled));
   }

   private void sendHelp(CommandSender sender) {
      sender.sendMessage(PREFIX + "§fCommands");
      sender.sendMessage("§7/kestrel info §8- plugin, model and learning state");
      sender.sendMessage("§7/kestrel flags <player> §8- violations and model score");
      sender.sendMessage("§7/kestrel whitelist <player> §8- toggle full bypass");
      sender.sendMessage("§7/kestrel train <cheat|legit> <player> §8- mark a session");
      sender.sendMessage("§7/kestrel reset learning §8- clear learned sessions");
      sender.sendMessage("§7/kestrel algorithms §8- list detection algorithms");
      sender.sendMessage("§7/kestrel export csv §8- export learning data");
      sender.sendMessage("§7/kestrel model <info|provider|test> §8- model controls");
      sender.sendMessage("§7/kestrel anti-esp <info|refresh> §8- anti-ESP status");
      sender.sendMessage("§7/kestrel debug <player> [on|off] §8- movement debug logs");
      sender.sendMessage("§7/kestrel scripts §8- list script checks and algorithms");
      sender.sendMessage("§7/kestrel modules §8- list Java extension modules");
      sender.sendMessage("§7/kestrel links §8- Modrinth and Discord links");
      sender.sendMessage("§7/kestrel reload §8- reload config, scripts and modules");
      sender.sendMessage("§7/kestrel alerts §8- toggle alerts");
   }

   private static String state(boolean value) {
      return value ? "§ayes" : "§cno";
   }

   private static String toggle(boolean enabled) {
      return enabled ? "§aenabled" : "§cdisabled";
   }

   private String accuracy(CombatEngine engine) {
      double accuracy = engine.getAccuracy();
      return accuracy < 0.0 ? "n/a" : String.format("%.1f%%", accuracy * 100.0);
   }

   @Nullable
   public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
      if (args.length == 1) {
         return Arrays.asList("info", "flags", "whitelist", "train", "reset", "algorithms", "export", "model", "anti-esp", "debug", "scripts", "modules", "links", "reload", "alerts");
      }

      if (args.length == 2) {
         if (args[0].equalsIgnoreCase("train")) {
            return Arrays.asList("cheat", "legit");
         }

         if (args[0].equalsIgnoreCase("reset")) {
            return List.of("learning");
         }

         if (args[0].equalsIgnoreCase("export")) {
            return List.of("csv");
         }

         if (args[0].equalsIgnoreCase("model")) {
            return Arrays.asList("info", "provider", "test");
         }

         if (args[0].equalsIgnoreCase("anti-esp")) {
            return Arrays.asList("info", "refresh");
         }

         if (args[0].equalsIgnoreCase("flags") || args[0].equalsIgnoreCase("whitelist") || args[0].equalsIgnoreCase("debug")) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).collect(Collectors.toList());
         }

         return List.of();
      }

      if (args.length == 3) {
         if (args[0].equalsIgnoreCase("model") && args[1].equalsIgnoreCase("provider")) {
            return Arrays.asList("local", "api", "remote", "http");
         }

         if (args[0].equalsIgnoreCase("train") || args[0].equalsIgnoreCase("flags") || args[0].equalsIgnoreCase("whitelist") || args[0].equalsIgnoreCase("model") && args[1].equalsIgnoreCase("test")) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).collect(Collectors.toList());
         }

         return List.of();
      }

      return List.of();
   }
}