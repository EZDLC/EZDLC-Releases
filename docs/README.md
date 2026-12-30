# Документация EZDLC (Counter-Mine / BigCraft)

Добро пожаловать в исходники **EZDLC** — клиента под Minecraft `1.21.11` (Fabric) для Counter-Mine серверов (**CherryPizza / Counter-Mine 2** и **BigCraft**).

Эта база знаний написана специально для тех, кто хочет разобраться, как устроен клиент изнутри, и спокойно допиливать модули, детекторы, автошут или визуалы под себя.

---

## Оглавление («по полочкам»)

### 1. Серверы и различия площадок
- [BigCraft vs CherryPizza (Counter-Mine 2)](servers/bigcraft-vs-cherrypizza.md) — чем отличаются два сервера: модели и NBT, определение тиммейтов/смертей, заморозка раунда, шрифты/глифы, отдача, скинченджер и ограничения по движению.

### 2. Модели и 3D-хитбоксы
- [JSON-модели и расчёт хитбоксов](models/json-models-and-hitboxes.md) — зачем клиенту JSON-модели из ресурспака, как достаётся `modelId` из NBT, как резолвятся `parent`-цепочки и как из `"from"`/`"to"` + матриц `ItemDisplayEntity` строятся точные 3D-хитбоксы (`ModelHitbox`).

### 3. Детекторы (игроки, оружие, предметы, эффекты)
- [ESP: детект игроков, команды и жив/мёртв](detectors/player-detection-and-esp.md) — как клиент находит игроков без `PlayerEntity` (через `ItemDisplayEntity`), связывает части тела (`Head`, `Body`, `Arms`, `Legs`), определяет своих/врагов и интерполирует позиции.
- [Детект оружия, прицела, гранат, бомбы и эффектов](detectors/weapon-and-item-detection.md) — как `GunDetector`, `ItemDetector` и `EffectTracker` распознают пушки, скоуп, лежащую C4, дым, огонь и ослепление.

### 4. Движение и боевая логика
- [AutoStop и уязвимость нулевого моушена](movement/autostop-and-exploits.md) — почему сервер позволяет ставить `0` motion на клиенте, как устроены режимы `Full`, `Partial`, `Legit`, `LegitPartial` и зачем нужен дополнительный пакет остановки на CherryPizza.
- [Стрельба, пакеты и ротации (`AutoShoot` / `AntiAim`)](combat/shooting-and-rotations.md) — порядок тика и пакетов, `AngleConnection` с приоритетами `TaskPriority`, прострел стен (`PenetrationUtil`) и встроенные дебаггеры (`CMDebugger`, `ModelExtraDebugger`).

---

## Быстрый старт по структуре кода

Если вы впервые открываете проект, основные точки входа лежат здесь:

| Что искать | Где находится |
| :--- | :--- |
| Инициализация менеджеров и трекеров | [`Initialization.java`](../src/main/java/ezdlc/Initialization.java), [`Manager.java`](../src/main/java/ezdlc/manager/Manager.java) |
| Ядро Counter-Mine данных (игроки, матч, комбат) | [`CMData.java`](../src/main/java/ezdlc/countermine/core/CMData.java), [`CMPlayer.java`](../src/main/java/ezdlc/countermine/core/CMPlayer.java) |
| Профили серверов | [`ServerManager.java`](../src/main/java/ezdlc/countermine/server/ServerManager.java), [`BigCraftServer.java`](../src/main/java/ezdlc/countermine/server/impl/BigCraftServer.java), [`CherryPizzaServer.java`](../src/main/java/ezdlc/countermine/server/impl/CherryPizzaServer.java) |
| Работа с ресурспаком, JSON и 3D-хитбоксами | [`ModelUtil.java`](../src/main/java/ezdlc/countermine/model/ModelUtil.java), [`ModelHitboxCalculator.java`](../src/main/java/ezdlc/countermine/model/ModelHitboxCalculator.java), [`ModelHitbox.java`](../src/main/java/ezdlc/countermine/model/ModelHitbox.java) |
| Детекторы | [`PlayerTracker.java`](../src/main/java/ezdlc/countermine/trackers/PlayerTracker.java), [`GunDetector.java`](../src/main/java/ezdlc/countermine/trackers/gun/GunDetector.java), [`ItemDetector.java`](../src/main/java/ezdlc/countermine/trackers/item/ItemDetector.java), [`EffectTracker.java`](../src/main/java/ezdlc/countermine/trackers/EffectTracker.java) |
| Остановка и мувмент | [`AutoStop.java`](../src/main/java/ezdlc/util/move/AutoStop.java), [`Settings.java`](../src/main/java/ezdlc/modules/impl/misc/Settings.java) |
| Автошут и ротации | [`AutoShoot.java`](../src/main/java/ezdlc/modules/impl/rage/autoshoot/AutoShoot.java), [`ShootExecutor.java`](../src/main/java/ezdlc/modules/impl/rage/autoshoot/ShootExecutor.java), [`AngleConnection.java`](../src/main/java/ezdlc/util/ray/AngleConnection.java) |
| Регистрация всех модулей | [`ModuleRepository.java`](../src/main/java/ezdlc/modules/module/ModuleRepository.java) |
| Встроенные визуальные дебаггеры | [`CMDebugger.java`](../src/main/java/ezdlc/countermine/debuggers/CMDebugger.java), [`ModelExtraDebugger.java`](../src/main/java/ezdlc/countermine/debuggers/ModelExtraDebugger.java) |

---

## Общая схема работы за 1 тик

```text
CMData.on(TickEvent) [Priority.HIGHEST]
  ├── MatchTracker.onTick()      -> проверяет старт раунда (freeze), слот, смерть (SPECTATOR)
  ├── PlayerTracker.refreshAll() -> ищет головы ItemDisplayEntity и привязывает части тела
  ├── cachedPlayers = snapshot   -> обновляет потокобезопасный список CMPlayer
  └── CombatTracker.onTick()     -> трекает киллы / боёвку

WorldRenderEvent [каждый кадр рендера]
  ├── CMData.on(WorldRenderEvent) -> интерполирует позиции/кватернионы и пересчитывает ModelHitbox
  ├── AutoShoot.scan()            -> выбирает цель, мультипоинт, обновляет ротацию и запускает выстрел
  └── ESP / BulletTracer / Debug  -> рисует визуалы по уже готовым данным CMPlayer
```
