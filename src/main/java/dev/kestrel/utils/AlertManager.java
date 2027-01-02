package dev.kestrel.utils;

import dev.kestrel.KestrelAC;
import dev.kestrel.ml.PredictionResult;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class AlertManager implements Listener {
   private static final TextColor SCORE_LOW_COLOR = TextColor.color(16733525);
   private static final TextColor SCORE_OK_COLOR = TextColor.color(5635925);
   private final KestrelAC plugin;
   private final AlertRegistry alertReceivers = new AlertRegistry();

   public AlertManager(KestrelAC plugin) {
      this.plugin = plugin;
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
      for (Player player : Bukkit.getOnlinePlayers()) {
         if (player.hasPermission("kestrel.alerts")) {
            this.alertReceivers.enable(player.getUniqueId());
         }
      }
   }

   @EventHandler
   public void onJoin(PlayerJoinEvent event) {
      if (event.getPlayer().hasPermission("kestrel.alerts")) {
         this.alertReceivers.enable(event.getPlayer().getUniqueId());
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      this.alertReceivers.disable(event.getPlayer().getUniqueId());
   }

   public void sendAlert(Player suspect, String check, String detail, int vl, PredictionResult engine) {
      String prefix = this.plugin.getKestrelConfig().getAlertPrefix();
      TextComponent line = (TextComponent)Component.text(
            prefix + "§f" + suspect.getName() + " §7failed §c" + check + " §8· §7" + detail + " §8· §7VL §f" + vl
         );
      if (engine != null && this.plugin.getCombatEngine().isTrusted()) {
         TextColor scoreColor = engine.getConfidence() >= 0.5 ? SCORE_OK_COLOR : SCORE_LOW_COLOR;
         line = line.append(Component.text(" §8· §7score ")).append(Component.text(this.score(engine.getConfidence())).color(scoreColor));
      }

      String hover = this.buildHover(suspect, check, detail, vl, engine);
      Component message = line.hoverEvent(HoverEvent.showText(Component.text(hover)))
         .clickEvent(ClickEvent.runCommand("/kestrel flags " + suspect.getName()));
      this.broadcast(message);
      if (this.plugin.getKestrelConfig().isLogViolations()) {
         this.plugin.getLogger().info("[ALERT] " + suspect.getName() + " | " + check + " | " + detail + " | VL:" + vl + (engine != null ? " | score:" + this.score(engine.getConfidence()) : ""));
      }
   }

   public void sendKestrelAlert(Player suspect, PredictionResult prediction) {
      String prefix = this.plugin.getKestrelConfig().getAlertPrefix();
      TextColor scoreColor = prediction.getConfidence() >= 0.5 ? SCORE_OK_COLOR : SCORE_LOW_COLOR;
      Component message = ((TextComponent)Component.text(prefix + "§7kestrel §f" + suspect.getName() + " §8· §7score "))
            .append(Component.text(this.score(prediction.getConfidence())).color(scoreColor))
            .hoverEvent(HoverEvent.showText(Component.text(this.buildKestrelHover(prediction.getConfidence()))))
            .clickEvent(ClickEvent.runCommand("/kestrel flags " + suspect.getName()));
      this.broadcast(message);
   }

   private String buildHover(Player player, String check, String detail, int vl, PredictionResult prediction) {
      String hover = "§7KestrelAC\n"
         + "§8Player §7" + player.getName() + "\n"
         + "§8Check §c" + check + "\n"
         + "§8Detail §7" + detail + "\n"
         + "§8VL §7" + vl;
      if (prediction != null) {
         hover = hover + "\n§8Score §7" + this.score(prediction.getConfidence()) + "\n§8Verdict §7" + this.tier(prediction.getConfidence()) + "\n\n§71.0000 = clean, 0.0000 = cheat\n§7Click to view flags";
      } else {
         hover = hover + "\n§7Click to view flags";
      }

      return hover;
   }

   private String buildKestrelHover(double score) {
      return "§7KestrelAC\n"
         + "§8Score §7" + this.score(score) + "\n"
         + "§8Verdict §7" + this.tier(score) + "\n\n"
         + "§71.0000 = clean, 0.0000 = cheat\n"
         + "§a/kestrel train legit §7<player>\n"
         + "§c/kestrel train cheat §7<player>";
   }

   private String tier(double score) {
      if (score >= 0.9) {
         return "§aClean";
      } else if (score >= 0.7) {
         return "§2Likely clean";
      } else if (score >= 0.5) {
         return "§eSuspicious";
      } else if (score >= 0.3) {
         return "§6High suspicion";
      } else {
         return "§cLikely cheating";
      }
   }

   private String score(double score) {
      return String.format("%.4f", score);
   }

   private void broadcast(Component message) {
      Bukkit.getOnlinePlayers().stream().filter(p -> this.alertReceivers.isEnabled(p.getUniqueId())).forEach(p -> p.sendMessage(message));
   }

   public void toggleAlerts(Player player) {
      if (this.alertReceivers.toggle(player.getUniqueId())) {
         player.sendMessage(this.plugin.getKestrelConfig().getAlertPrefix() + "§7Alerts enabled.");
      } else {
         player.sendMessage(this.plugin.getKestrelConfig().getAlertPrefix() + "§7Alerts disabled.");
      }
   }
}