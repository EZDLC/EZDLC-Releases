# Детект оружия, прицела, предметов и эффектов

Как и в случае с игроками, оружие в руках, гранаты, бомба, дым и пятна крови на Counter-Mine серверах реализованы через `DisplayEntity.ItemDisplayEntity` и элементы HUD.

---

## 1. Детект оружия в руках и прицела (`GunDetector`)

Класс: [`GunDetector.java`](../../src/main/java/ezdlc/countermine/trackers/gun/GunDetector.java), список оружия: [`GunType.java`](../../src/main/java/ezdlc/countermine/trackers/gun/GunType.java).

### Как определяется оружие в руках
Вся логика крутится в `GunDetector.on(TickEvent)` (`Priority.HIGH`):
1. Берётся список пассажиров локального игрока: `mc.player.getPassengerList()`.
   На Counter-Mine модель от первого лица (пушка + руки) прицеплена как `ItemDisplayEntity`-пассажиры к `mc.player`!
2. Из каждого `ItemDisplayEntity` (игнорируя модели с `"gloves"` или `"arms"` в `modelId`) берётся JSON и **1 уровень `parent` JSON** (`getModelData`, кэшируется на 5 секунд в `modelCache`; промахи кэшируются в `negativeCache` на 3 секунды).
3. Далее вызывается `GunType.getByJson(modelJson, parentJson)`:
   - У каждого значения в `GunType` есть массив сигнатур (координатные куски `"from"`/`"to"` без пробелов, отдельно под CherryPizza и под BigCraft — например, у `GLOCK_18` три сигнатуры, последняя для BigCraft).
   - Проверка идёт по подстроке (`contains`) как по обычному, так и по сжатому без пробелов JSON (`replace(" ", "")`).
4. **Тонкость со `SMOKE` и `CT_MOLOTOV`**:
   У дымовой гранаты и CT-молотова одинаковая геометрия модели (и общая сигнатура `[5.25, 0.0, 5.5]`). Если совпало одно из них — дополнительно вызывается `ItemDetector.detect(detectedEntity)` (проверяет имя модели или текстурный отпечаток `ImageFingerprint`), чтобы точно отличить `SMOKE` от `CT_MOLOTOV`.
5. **Защита от мигания при выстреле/прицеливании**:
   Когда игрок прицеливается в снайперку или зажимает в спрее (`AutoShoot.isSpraying()` / `TriggerBot.isSpraying()`), сервер на время скрывает пассажирскую модель пушки — `GunDetector` сохраняет последний непустой `currentGun`, пока идёт прицел или спрей (строки 145-149).

### Как определяется прицел (`ScopeType`)
В `GunDetector.updateScopeState()` + `detectScope()`:
- Когда вы открываете прицел на оружии с `hasScope()` (`SSG_08`, `AWP`, `SCAR_20`, `G3SG1`, `AUG`, `SG_553`), сервер **удаляет `ItemDisplayEntity` оружия из `mc.player.getPassengerList()`** и рисует оверлей прицела.
- Если в пассажирах нет ни одного `ItemDisplayEntity`, `detectScope()` возвращает `true`.
- Для снайперок с двойным зумом (`NONE` -> `FIRST` -> `SECOND` -> `NONE`) состояние переключается по `ClickEvent.ClickType.USE`, а при выстреле (`preShoot()`) запоминается `scopeTypeBeforeAttack`, чтобы после перезарядки/открытия зума корректно восстановить шаг прицела (`ScopeStep`).

---

## 2. Детект предметов и гранат в мире (`ItemDetector`)

Класс: [`ItemDetector.java`](../../src/main/java/ezdlc/countermine/trackers/item/ItemDetector.java), типы предметов: [`ItemType.java`](../../src/main/java/ezdlc/countermine/trackers/item/ItemType.java).

Каждые 2 тика (`tickCounter % 2 == 0`) `ItemDetector.onTick()` сканирует `ItemDisplayEntity` в радиусе `96` блоков (кроме пассажиров `mc.player`):

1. **Быстрый отсев мусора (`isQuickReject`)**: сразу пропускаются модели, в названии которых есть `smoke_sprite`, `blood`, `particle`, `gloves`, `arms`, `arm_`, `sleeve`, `player_skin`, `muzzle`, `bullet`, а также JSON с `getBloodFingerprint()`.
2. **Кэш классификации (`classificationCache` / `nonTargetModelIds`)**:
   - Сначала пробует определить как оружие/гранату/нож/дефьюз через `GunType.getByJson(...)` (если это не дым/молик, результат сразу кэшируется по `modelId`).
   - Если это `SMOKE` или `CT_MOLOTOV`: проверяет сначала ключевые слова в `modelId` (`smoke`, `molotov`, `incendiary`, `fire`), а если их нет — считает **отпечаток текстуры (`ImageFingerprint`)** из `BakedQuad.sprite()` (`getFingerprintCached`) и сопоставляет с константами в `ItemType`.
   - Иначе пробует `ItemType.getByJson(...)`.
3. **Как детектится бомба C4 на земле (`ItemType.BOMB`)**:
   Если JSON-сигнатуры не сработали, `ItemDetector` вычисляет визуальный размер модели в мире через `ModelUtil.getVisualBBox(display)` (прогоняет вершины всех `BakedQuad` в `ItemRenderState`) и сравнивает среднюю длину стороны бокса:
   ```java
   float len = Math.round(box.getAverageSideLength() * 1000000F) / 1000000F;
   if (Math.abs(len - 0.490479) <= 1e-4) -> ItemType.BOMB
   ```
   Эта константа `0.490479` позволяет стабильно находить заложенную или выброшенную бомбу независимо от имени модели.

---

## 3. Как работает `ImageFingerprint`

Класс: [`ImageFingerprint.java`](../../src/main/java/ezdlc/util/image/ImageFingerprint.java).

Когда сервер хеширует имена файлов в ресурспаке (или у разных предметов одинаковая геометрия, как у Smoke и Molotov, или символы в BossBar нарисованы PNG-иконками), мы берём `NativeImage` текстуры и считаем строку формата:
```text
<width>x<height>_<format>:<pixelHash>:<alphaHash>
```
- `pixelHash` — сэмплированный FNV-подобный хэш цветов пикселей (с шагом `max(1, max(w, h) / 16)`).
- `alphaHash` — 64-битная битовая маска прозрачности (шаг `max(1, max(w, h) / 8)`, порог альфы `> 10`).

Используется в двух местах:
1. В `GlyphManager` / `MatchTracker` — чтобы читать BossBar-иконки (`CT`, `T`, `NO_AMMO`, `BOMB_PLANTED`, `BOMB_DEFUSED`).
2. В `ItemDetector` — чтобы различать гранаты по их реальной текстуре на `BakedQuad`.

---

## 4. Эффекты боя: дым, огонь, флешка (`EffectTracker`)

Класс: [`EffectTracker.java`](../../src/main/java/ezdlc/countermine/trackers/EffectTracker.java).

- **Флешка (`isFlashed()`, `getFlashRemainingMs()`)**: ловит пакеты `TitleFadeS2CPacket`, `TitleS2CPacket`, `ClearTitleS2CPacket` и синхронизируется с `InGameHudAccessor.getTitleRemainTicks()` (за вычетом 5 тиков `FLASH_REMAINING_OFFSET_TICKS`).
- **Дым (`smokeClusters`)**: раз в 3 тика собирает `ItemDisplayEntity` с моделью `"smoke_sprite_transparent"`, объединяет соседние спрайты (`squaredDistanceTo <= 4.0`) в кластеры `SmokeCluster`, строит по ним точные `ModelHitbox` и объёмный `SmokeShellMesh`. Метод `isEntityInSmoke(CMPlayer)` проверяет пересечение лучей из глаз до головы/тела/рук/ног игрока с этими кластерами.
- **Огонь / Молотов (`fireClusters`)**: перехватывает входящие `ParticleS2CPacket` с `ParticleTypes.FLAME` и `ParticleTypes.SOUL_FIRE_FLAME` (TTL 7.1 сек) и кластеризует их в зоны огня радиусом ~2 блока.
