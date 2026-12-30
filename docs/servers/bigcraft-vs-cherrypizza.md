# BigCraft vs Counter-Mine 2 (CherryPizza)

Вся разница между двумя серверами вынесена за интерфейс [`CMServer`](../../src/main/java/ezdlc/countermine/server/CMServer.java) и базовый класс [`AbstractCMServer`](../../src/main/java/ezdlc/countermine/server/AbstractCMServer.java). Выбор активного профиля делает [`ServerManager`](../../src/main/java/ezdlc/countermine/server/ServerManager.java).

- **CherryPizza** определяется по подстроке `cherry.pizza` в адресе сервера и используется **как fallback по умолчанию** (даже в одиночке или при неизвестном адресе).
- **BigCraft** определяется по подстроке `bigcraft.pro`.

Ниже — все ключевые отличия на уровне протокола, ресурспака и игровой механики.

---

## Сводная таблица отличий

| Механика | CherryPizza (Counter-Mine 2) | BigCraft |
| :--- | :--- | :--- |
| Класс сервера | `CherryPizzaServer` | `BigCraftServer` |
| Namespace моделей в ресурспаке | `minecraft:models/item/...` | `bcs:models/item/...` |
| Откуда берётся ID модели из `ItemStack` | `DataComponentTypes.ITEM_MODEL` | Сначала `DataComponentTypes.CUSTOM_MODEL_DATA` (`getString(0)`), затем fallback на `ITEM_MODEL` |
| Невалидные `Identifier` в `parent` | Бросает исключение (не игнорируются) | То же (по умолчанию `false`) |
| Определение тиммейта | По наличию непустого `TextDisplayEntity` над головой | Так же, но **фиксируется при старте раунда** (`!isBigCraft() \|\| !isRoundStarted()`) |
| Определение жив/мёртв (`5x5`) | По `TextDisplayEntity` (есть текст у союзника / пустой `TextDisplayEntity` у врага) | Через `deadPlayers` + проверка геометрии частей (`legs.y > head.y` или высота модели `(maxY - minY) <= 0.4`) |
| Старт раунда (фриз) | Атрибут `MOVEMENT_SPEED <= 0` | Модификатор атрибута `MOVEMENT_SPEED` с ID `bcs:freeze` |
| Шрифт для HUD-иконок | `glyphs:font/font.json` | `bcs:font/font.json` |
| Парсинг путей текстур шрифта | `minecraft:textures/<file>` (если без `:`) | `Identifier.of(file).withPrefixedPath("textures/")` |
| Отпечаток иконки скоупа (`SCOPE_FINGERPRINT`) | `128x128_RGBA:df7bd89760110848:ffe3c1808080c1e3` | `128x128_RGBA:63d097e7f26d66fa:ffe3c1808080c1e3` |
| Иконки заложенной/обезвреженной бомбы | Не заполнены (`Set.of()`, `null`) | Набор из 5 отпечатков `BOMB_PLANTED_FINGERPRINTS` + `BOMB_DEFUSED_FINGERPRINT` |
| Множитель отдачи (`getRecoilFactor`) | `0.35f` | `0.4f` |
| `SkinChanger` | Поддерживается (`true`) | Отключён (`false`) |
| `AutoStop` в воздухе + доп. пакет | Разрешён полный `AutoStop` в воздухе + шлётся `sendStopPacket()` | `PlayerTravelEvent` в воздухе **не отменяется**, `AutoStop` при `onlyOnGround` не стопит в воздухе, `sendStopPacket()` **отключён** |

---

## Разбор по пунктам

### 1. Ресурспак, NBT-компоненты и модели (`ModelUtil`)
На обоих серверах игроки, оружие, гранаты и декорации сделаны через кастомные модели предметов внутри `ItemDisplayEntity`, но устроены по-разному:

- **CherryPizza** хранит путь к модели в современном 1.21+ компоненте `DataComponentTypes.ITEM_MODEL` и кладёт JSON-файлы в стандартный namespace `minecraft` (`assets/minecraft/models/item/...`).
- **BigCraft** использует свой namespace `bcs` (`assets/bcs/models/item/...`), а идентификатор модели чаще передаётся строкой в `DataComponentTypes.CUSTOM_MODEL_DATA` (`customModelData.getString(0)`), хотя для части предметов всё равно может быть `ITEM_MODEL`.
- На BigCraft головы игроков дополнительно могут иметь `modelId` с префиксом `cos_head_` (кастомные головы-косметика), поэтому `BigCraftServer.isHead()` проверяет и `modelId.startsWith("cos_head_")`, и геометрический паттерн `HEAD_PATTERN`.

### 2. Геометрические паттерны частей тела
На обоих серверах у моделей головы, тела, рук и ног отличаются координаты `"from"` / `"to"` в JSON:
- **CherryPizza**: голова — `"from":[7.765625,8.0,7.765625],"to":[8.234375,8.46875,8.234375]`.
- **BigCraft**: голова — `"from":[7.78906,8.0,7.78906],"to":[8.21094,8.42188,8.21094]`, плюс отдельный набор паттернов для брони/груди/рук/ног и дополнительный префикс `"gloves"` для рук.

### 3. Тиммейты и проверка «жив или мёртв»
- На **CherryPizza** над головой живого союзника висит `TextDisplayEntity` с ником/текстом, а над врагом — `TextDisplayEntity` с пустым текстом (`literalString == null` или пустая строка). Когда игрок умирает в `5x5`, этот `TextDisplayEntity` пропадает — по этому признаку `AbstractCMServer.isAlive()` сразу понимает смерть. В режиме `DeathMatch` проверка переключается на геометрию частей (`isAliveByParts()`).
- На **BigCraft** `isAlive()` работает иначе:
  1. До старта раунда (`!cmData.isRoundStarted()`) список `deadPlayers` очищается и все считаются живыми.
  2. После старта раунда проверяется положение хитбоксов: если центр ног стал выше центра головы (`legs.y > head.y`) или вертикальный разброс всех частей тела `maxY - minY <= 0.4` (моделька легла/схлопнулась в труп), UUID игрока заносится в `deadPlayers` до конца раунда.
  3. Тиммейт на BigCraft обновляется только до старта раунда (`!isBigCraft() || !isRoundStarted()` в `CMPlayer.update()`), чтобы случайный текст над головой в бою не сломал цвет ESP и таргетинг.

### 4. Фриз перед началом раунда (`MatchTracker.onTick`)
- На **CherryPizza** сервер перед стартом раунда выставляет базовый атрибут `EntityAttributes.MOVEMENT_SPEED <= 0`. Как только скорость становится `> 0`, клиент считает, что раунд начался (`roundStarted = true`).
- На **BigCraft** скорость не обнуляется напрямую — вместо этого вешается модификатор атрибута `MOVEMENT_SPEED` с идентификатором `bcs:freeze`. Пока он висит, `roundStarted = false`.

### 5. HUD, глифы и отпечатки (`GlyphManager` + `MatchTracker`)
Оба сервера рисуют статус раунда, команду (CT / T), отсутствие патронов, бомбу и прицел через кастомные символы юникода в BossBar/HUD. Клиент декодирует шрифт (`font.json`), считает pixel/alpha-хэш каждой PNG-иконки через [`ImageFingerprint`](../../src/main/java/ezdlc/util/image/ImageFingerprint.java) и сравнивает с константами в `CherryPizzaServer` / `BigCraftServer`.

> Обратите внимание: `CT_FINGERPRINT`, `T_FINGERPRINT` и `NO_AMMO_FINGERPRINT` у серверов совпадают, а вот текстура прицела (`SCOPE_FINGERPRINT`) отличается.

### 6. Мувмент, прыжки и `AutoStop`
- **CherryPizza** почти не валидирует движение: `AutoStop` в режиме `Full` может отменять `PlayerTravelEvent` даже в прыжке, а перед выстрелом `ShootExecutor.sendStopPacket()` досылает мгновенный пакет `PlayerMoveC2SPacket.Full` + `ClientTickEndC2SPacket`.
- **BigCraft** строже: в воздухе `AutoStop` не отменяет `PlayerTravelEvent`, сохраняет вертикальную скорость (`resolveVerticalVelocity` возвращает `currentY`), `AutoShoot` не стреляет с оружием `onlyOnGround` в прыжке (кроме пикового окна `|vy| <= 0.05` для разрешённых пушек вроде `SSG_08`), а `sendStopPacket()` полностью отключён (`if (isBigCraft()) return;`).
