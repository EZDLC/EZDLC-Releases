# ESP: как работает детект игроков (без рендера)

Главный секрет Counter-Mine серверов: **настоящих `PlayerEntity` противников вокруг вас либо нет, либо их модель и хитбоксы полностью подменены на `DisplayEntity.ItemDisplayEntity`**. Поэтому обычный читерский ESP по `mc.world.getPlayers()` здесь бесполезен.

Всю логику детекта держат 4 класса:
- [`CMData`](../../src/main/java/ezdlc/countermine/core/CMData.java) — точка входа и хранение снапшота `cachedPlayers`;
- [`PlayerTracker`](../../src/main/java/ezdlc/countermine/trackers/PlayerTracker.java) — поиск голов, привязка частей тела и кэши;
- [`CMServer`](../../src/main/java/ezdlc/countermine/server/CMServer.java) / [`AbstractCMServer`](../../src/main/java/ezdlc/countermine/server/AbstractCMServer.java) (и реализации `CherryPizzaServer` / `BigCraftServer`) — серверные правила поиска голов, команд и смерти;
- [`CMPlayer`](../../src/main/java/ezdlc/countermine/core/CMPlayer.java) — итоговая сущность игрока со всеми хитбоксами и интерполяцией.

---

## Пошаговый пайплайн детекта

Каждый тик `CMData.on(TickEvent)` вызывает `playerTracker.refreshAll()`, который состоит из двух фаз:

### Фаза 1: Поиск голов игроков (`PlayerTracker.detectPlayers`)
Сервер спавнит игрока как набор отдельных `ItemDisplayEntity` (голова, торс, левая/правая рука, ноги, броня, перчатки). У каждого игрока **есть ровно одна корневая `ItemDisplayEntity` головы** — именно её UUID становится UUID объекта `CMPlayer`.

Как ищутся головы (в `CherryPizzaServer.detectPlayers` и `BigCraftServer.detectPlayers`):
1. В радиусе `100` блоков вокруг `mc.player` собираются все `DisplayEntity.ItemDisplayEntity`.
2. Отбрасываются сущности, сидящие в `mc.player.getPassengerList()` (это модели **нашего собственного** оружия/рук от первого лица!), а также боты (`server.isBot(display)`).
3. Если UUID дисплея ещё не в `tracker.getHeadCache()`:
   - достаётся `modelId` из NBT (`ModelUtil.getModelIdFromNbt`);
   - подгружается полный JSON с учётом `parent` (`tracker.getModelFromCache(modelId)`);
   - вызывается `server.isHead(modelJson, modelId, display)`:
     - на **CherryPizza** проверяется наличие строки `HEAD_PATTERN`: `"from":[7.765625,8.0,7.765625],"to":[8.234375,8.46875,8.234375]`;
     - на **BigCraft** проверяется либо `modelId.startsWith("cos_head_")`, либо `HEAD_PATTERN`: `"from":[7.78906,8.0,7.78906],"to":[8.21094,8.42188,8.21094]`.
   - результат кэшируется в `headCache` (`true` / `false`), чтобы на следующих тиках не парсить JSON заново.
4. Для каждой найденной головы вычисляются:
   - `teammate` (союзник ли это);
   - `alive` (жив ли игрок).
5. В `playersMap` создаётся или обновляется `CMPlayer`, а пропавшие UUID удаляются (`playerMap.keySet().retainAll(currentIds)`).

> **Важно: не берите `modelId` за основной паттерн детекта!**  
> При каждом обновлении ресурспака на сервере имена/хэши моделей (`modelId`) перегенерируются и меняются. Поэтому `modelId` используется **только как ключ**, чтобы достать JSON-файл модели и закэшировать его на время текущей сессии. Основной стабильный паттерн — это именно геометрия `"from"` / `"to"` внутри самого `modelJson` (исключения вроде `cos_head_` на BigCraft — это лишь вспомогательный fallback для косметических голов).

---

### Фаза 2: Привязка остальных частей тела (`PlayerTracker.detectParts`)
Когда головы найдены, нужно собрать вокруг каждой головы торс, руки, перчатки и ноги, чтобы строить скелет, чамсы, боди-аим и хитбоксы прострела:

1. Вокруг `lerpedPos` каждого `CMPlayer` берётся область `±1.8` блока.
2. Для каждого `ItemDisplayEntity` рядом проверяется `bodyPartCache`:
   - достаётся `modelId` -> `modelJson`;
   - проверяется совпадение с паттернами из `server.getBodyPartPatterns()` (`Body`, `Arms`, `Legs`, `"gloves"`).
   - найденный паттерн сохраняется в `partPatterns` (по нему потом `ModelHitboxCalculator` понимает тип части: `Head`, `Body`, `Arms` или `Legs`).
3. **Владелец части (`partOwners`)**:
   - У одной и той же части тела запоминается UUID ближайшего `CMPlayer` в пределах `2.0` блоков (`squaredDistanceTo <= 4.0`).
   - Если владелец исчез или отошёл дальше `2.0` блоков от части — привязка сбрасывается и перепривязывается к ближайшему `CMPlayer`.
   - Итоговый список частей складывается в `playerParts.put(player.getUuid(), parts)`.

> Для чего используется реальная позиция `CMPlayer.getPos(entity)`?  
> У `ItemDisplayEntity` сервер часто смещает визуальную модель через `Transformation.getTranslation()`. Поэтому `CMPlayer.getPos(entity)` складывает `entity.getEntityPos()` + `translation`, а `CMPlayer.updateRotation()` достаёт `leftRotation`.

---

## Как определяется союзник vs враг (`isTeammate`)

В Counter-Mine тиммейты отличаются наличием таблички с ником над головой:
- Метод `AbstractCMServer.isTeammate(Vec3d pos)` сканирует `DisplayEntity.TextDisplayEntity` в области:
  `x ± 0.8`, `y .. y + 2.5`, `z ± 0.8`.
- Если найден `TextDisplayEntity` с непустым текстом (`!text.trim().isEmpty()`) — это **союзник** (`teammate = true`).
- В режиме **DeathMatch** (`Settings.getInstance().getMode().isSelected("DeathMatch")`) проверка тиммейтов отключена — все считаются врагами.
- На **BigCraft** флаг `teammate` обновляется только до старта раунда (`!isRoundStarted()`), чтобы в бою случайно залетевший текст не перекрасил врага в тиммейта.

---

## Как определяется жив игрок или мёртв (`isAlive`)

Здесь логика зависит от сервера и режима игры:

1. **CherryPizza — режим `5x5`** (`AbstractCMServer.isAlive`):
   - У **союзника**: жив, пока над ним есть `TextDisplayEntity` с непустым текстом (`checkTextDisplayExistsWithText`).
   - У **врага**: жив, пока над ним есть пустой `TextDisplayEntity` (`checkTextDisplayExistsWithoutText` — пустая строка/null). Как только враг умирает, сервер удаляет его `TextDisplayEntity` раньше или независимо от регдолла.
2. **CherryPizza — режим `DeathMatch`** (`AbstractCMServer.isAliveByParts`):
   - Проверяет хитбоксы ног и головы: если `legsY > headY` или `Math.abs(headY - legsY) <= 0.4`, игрок мёртв.
   - Дополнительно проверяет вертикальный разброс всех частей `playerParts`: если `maxY - minY <= 0.4`, игрок мёртв.
3. **BigCraft** (`BigCraftServer.isAlive`):
   - До старта раунда очищает `deadPlayers` и считает всех живыми.
   - После старта раунда если игрок попал в `deadPlayers` — остаётся мёртвым до `RoundEvent` / смены мира.
   - Игрок помечается мёртвым (`deadPlayers.add`), если `legs.getCenter().y > head.getCenter().y` либо разброс по Y среди `playerParts` `<= 0.4` (тело упало/схлопнулось).

---

## Интерполяция и обновление хитбоксов (`WorldRenderEvent`)

В начале каждого кадра (`CMData.on(WorldRenderEvent)` с `Priority.HIGHEST`) вызывается `playerTracker.updateLerpedPositions(partialTicks)`:
- `CMPlayer.updateLerped(tickDelta)` интерполирует `lerpedPos` и делает `slerp` для `lerpedRotation`.
- Вызывается `updateLerpedBoxes()` -> `ModelHitboxCalculator.calculateHitboxes(this, ALL_POINTS, true)`.
- Все готовые `ModelHitbox` раскладываются по спискам (`headHitboxes`, `bodyHitboxes`, `armsHitboxes`, `legsHitboxes`) и общим AABB (`lerpedHeadBox`, `lerpedBodyBox`, `lerpedArmsBox`, `lerpedLegsBox`, `lerpedFullBodyBox`).

Вся остальная логика (`ESP`, `AutoShoot`, `TriggerBot`, `AimAssist`, `BackTrack`) читает уже готовый, потокобезопасный `cmData.getPlayers()`.
