// AuraBait: после убийства или побега противника дальше 6 блоков от атакующего
// невидимая приманка появляется за спиной, слева или справа от прицела.
// Если игрок попал по ней 3 раза за один тест, ставится флаг и растёт watch.
check({
  name: "AuraBait",
  type: "Combat",
  trigger: ["combat_end", "attack"],
  weight: 6,
  threshold: 12,
  handler: function (ctx) {
    var s = ctx.state;
    var now = (new Date()).getTime();

    if (ctx.trigger === "combat_end") {
      if (ctx.gameMode === "CREATIVE" || ctx.gameMode === "SPECTATOR") return false;
      if (ctx.reason !== "kill" && ctx.reason !== "escaped") return false;
      if (s.lastTest && now - s.lastTest < 15000) return false;
      if (s.decoyId) {
        ctx.despawnDecoy(s.decoyId);
        s.decoyId = null;
      }
      s.lastTest = now;
      s.hits = 0;
      s.reason = ctx.reason;
      s.victim = ctx.victim || "";
      s.decoyId = ctx.spawnDecoy({ distance: 2.7, durationMs: 5000 });
      if (!s.decoyId) s.lastTest = 0;
      return false;
    }

    if (ctx.trigger === "attack") {
      if (!ctx.targetIsDecoy || !s.decoyId || ctx.targetDecoyId !== s.decoyId) return false;
      s.hits = (s.hits || 0) + 1;
      if (s.hits < 3) return false;
      var hits = s.hits;
      var reason = s.reason || "combat";
      var watch = ctx.watch(35);
      ctx.despawnDecoy(s.decoyId);
      s.decoyId = null;
      s.hits = 0;
      s.lastTest = now;
      return "decoyHits=" + hits + " after=" + reason + " watch=" + Math.round(watch);
    }

    return false;
  }
});
