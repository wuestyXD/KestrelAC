KestrelAC scripts
=================

Скрипты лежат в plugins/KestrelAC/scripts:
  checks/*.js     - свои проверки (флаги, VL, пороги и наказания как у встроенных)
  algorithms/*.js - свои алгоритмы оценки вероятности чита (участвуют в ансамбле)
  examples/       - примеры, НЕ загружаются автоматически:
                    custom_check.js.example, custom_algorithm.js.example,
                    autoclicker_check.js.example, aim_snap_check.js.example,
                    underfoot_place_check.js.example, elytra_hover_check.js.example

После правки скриптов выполните /kestrel reload. Список загруженного: /kestrel scripts.
Скрипты исполняются в песочнице Rhino JavaScript: доступа к Java-классам нет,
на один вызов даётся 25 мс. Ошибка пишется в лог, после 10 ошибок скрипт отключается.
Если имя проверки совпадает со встроенной (Flight, Speed, Reach и т.д.), она будет отклонена.

ПРОВЕРКИ (scripts/checks/*.js)
------------------------------
check({
  name: "MyCheck",       // уникальное имя: [A-Za-z][A-Za-z0-9_]{1,31}
  type: "Custom",        // категория для алертов
  trigger: "move",       // move | attack | block_place | block_break | use_item | inventory_click | combat_end
                         // можно массив: trigger: ["combat_end", "attack"]
  weight: 2,             // вес флага 1..10, по умолчанию 2
  threshold: 15,         // порог проверки; можно переопределить в checks.yml:
                         // checks.mycheck.flag-threshold
                         // checks.mycheck.enabled: false
  cooldownMs: 0,         // не вызывать чаще чем раз в N мс на игрока
  enabled: true,
  handler: function (ctx) {
    // строка -> флаг с weight
    // { detail: "текст", weight: 3 } -> флаг со своим весом
    // false / null / undefined -> флага нет
    return false;
  }
});

Поля ctx:
  общие: player (ник), uuid, trigger, ping, cps, cpsVariance, totalViolations, world,
         x, y, z, yaw, pitch, state (объект состояния этого скрипта для игрока;
         очищается при выходе игрока)
  общие дополнительно: gameMode, sprinting, sneaking, swimming, gliding, inVehicle,
                       watchLevel (текущий уровень наблюдения 0..100)
  move:  dx, dy, dz, horizontalDistance, speed (блоков/с), onGround, packetIntervalMs
  attack: entityId, targetFound, targetType, targetName, targetHealth,
          targetReach (дистанция от глаз до хитбокса), targetAngle (градусы),
          targetIsDecoy (boolean), targetDecoyId (строка, если цель - приманка)
  block_break: action (START_DESTROY_BLOCK, STOP_DESTROY_BLOCK и т.д.)
  inventory_click: cursorItem (Material)
  combat_end: reason ("kill" или "escaped"), victim (ник игрока)
  block_place: blockPlaceValid, clickedX/Y/Z, placedX/Y/Z, face, placedHorizontalDistance, placedBelowFeet
  use_item: дополнительных полей нет

ФУНКЦИИ В ctx (доступны во всех скриптах-проверках):
  ctx.spawnDecoy({ distance: 2.7, angle: 180, durationMs: 5000, despawnOnLook: true })
      Создаёт невидимого неуязвимого жителя-приманку без ИИ (villager) на расстоянии 2.0..3.1
      блока. angle - градусы относительно взгляда игрока (180 = за спиной, 90/-90 = слева/справа);
      если не указан - случайно за спиной, слева или справа. Возвращает id приманки или null.
      Приманка исчезает через durationMs, при взгляде владельца в её сторону (<=35 градусов),
      если владелец отошёл дальше 8 блоков или вышел с сервера.
  ctx.despawnDecoy(id)          - убрать свою приманку, true/false
  ctx.watch(amount)             - поднять уровень наблюдения игрока (0..100), вернуть новый уровень
  ctx.distanceToEntity(id)      - расстояние до сущности по entityId или -1

Уровень наблюдения (watch) повышает предсказанную вероятность чита (до +0.35),
показывается в /kestrel flags и медленно спадает (на 1 за интервал затухания нарушений).

Встроенный скрипт checks/aura_bait.js (проверка AuraBait):
  После убийства игрока или побега противника дальше 6 блоков от атакующего
  (trigger combat_end) создаёт приманку за спиной, слева или справа от прицела.
  Если игрок попал по приманке 3 раза за один тест - флаг AuraBait (вес 6) и watch +35.
  При взгляде в сторону приманки она сразу удаляется, чтобы честный игрок её не задел.

ПРИМЕР ПРОВЕРКИ:
  check({ name: "MyMoveCheck", trigger: "move", handler: function (ctx) {
    if (ctx.speed > 12 && ctx.ping < 80) return "speed=" + ctx.speed.toFixed(2);
  }});

АЛГОРИТМЫ (scripts/algorithms/*.js)
-----------------------------------
algorithm({
  id: "my_algorithm",   // [a-z0-9_-]{2,32}, не совпадает с gaussian/network/heuristic
  score: function (ctx) {
    // число от 0 (точно чистый) до 1 (точно читер)
    return 0.5;
  }
});

Чтобы алгоритм заработал, добавьте его id в algorithms.yml:
  engine:
    algorithms: [gaussian, my_algorithm]
Итоговая вероятность - среднее по всем включённым готовым алгоритмам.
Скриптовые алгоритмы, как и встроенные, не наказывают сами: модель только добавляет +2 к порогу
проверки, когда вероятность чита <= 0.2.

Поля ctx алгоритма:
  features - объект с 16 нормализованными (0..1) признаками:
    cps, cps_variance, attack_angle, reach, multi_target,
    horizontal_speed_avg, horizontal_speed_max, vertical_speed_avg, vertical_speed_abs_max,
    yaw_delta_avg, pitch_delta_avg, timer_deviation_avg,
    fall_damage_ratio, scaffold_ratio, ping, violation_ratio
  values - те же 16 значений массивом в том же порядке
  ping, totalViolations, sessionMinutes

Замечание: reach нормализован как maxReach/6, поэтому честное копьё 26.3 даёт ~0.75.
