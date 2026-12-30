# JSON-модели и расчёт 3D-хитбоксов

На Counter-Mine серверах вместо стандартных моделей игроков и предметов используются кастомные ресурспаки: каждый объект в мире (голова, торс, рука, нога, оружие в руках, граната на земле) — это `DisplayEntity.ItemDisplayEntity` с предметом, у которого подменена JSON-модель.

Из-за этого стандартный ванильный `entity.getBoundingBox()` для них бесполезен — он вообще не соответствует реальному размеру и положению модельки. Поэтому клиенту нужны сами JSON-модели.

---

## 1. Зачем нам JSON-модели

JSON-модель даёт клиенту сразу **4 критически важные вещи**:

1. **Идентификация объекта (что это вообще такое?)**
   У разных предметов в ресурспаке хешированные или обезличенные имена (`modelId`), но координаты кубов `"from":[...],"to":[...]` внутри JSON уникальны для конкретной модели:
   - по ним `BigCraftServer` / `CherryPizzaServer` отличают голову, торс, руки и ноги игрока;
   - по ним `GunType.getByJson()` и `ItemType.getByJson()` понимают, какой именно ствол у нас в руках или валяется на полу;
   - по ним `EffectTracker` находит дым (`"smoke_sprite_transparent"`) и пятна крови (`getBloodFingerprint()`).
2. **Точный размер хитбокса (`localBox`)**
   В JSON элементы модели заданы в координатах `0..16` блока:
   ```json
   "from": [7.765625, 8.0, 7.765625],
   "to":   [8.234375, 8.46875, 8.234375]
   ```
   Делением на `16.0` клиент получает реальные размеры хитбокса в блоках (например, голова ~`0.47 × 0.47 × 0.47` блока, а не огромный 1x1x1 куб!).
3. **Устойчивость к обрезанным текстурам и 2D-слоям**
   В `ModelHitboxCalculator.extractCoreBoxFromModelJson()` берётся **самый объёмный элемент** (`dx * dy * dz`) из JSON — это отсекает мелкие декоративные детали (шлем, очки, антенны, пришитые аксессуары) и оставляет именно ядро хитбокса части тела.
4. **Анализ неизвестных моделей (`ModelExtraDebugger`)**
   При разработке под новые апдейты сервера можно посмотреть `Model ID`, `Model JSON`, количество элементов, слоёв и смещение визуальной модели от координат сущности.

---

## 2. Как мы получаем `modelId` и JSON

Весь этот процесс реализован в [`ModelUtil.java`](../../src/main/java/ezdlc/countermine/model/ModelUtil.java).

### Шаг 1. Достаём `modelId` из `ItemStack` (`ModelUtil.getModelIdFromNbt`)
У каждого `ItemDisplayEntity` берётся его `ItemStack` (или `display.getData().itemStack()`):
- Если активный сервер **BigCraft**, сначала читается компонент `DataComponentTypes.CUSTOM_MODEL_DATA` -> `getString(0)`.
- Если его нет (или сервер **CherryPizza**), читается компонент `DataComponentTypes.ITEM_MODEL`.
  Он кодируется через `codec.encodeStart(registryManager.getOps(NbtOps.INSTANCE), modelComponent)`, и если в результате `NbtCompound` есть ключ `"model"`, берётся строка оттуда (иначе `modelComponent.toString()`).

### Шаг 2. Читаем JSON из уже загруженного ресурспака (`ModelUtil.findHashedModel`)
Никакие файлы с диска руками парсить не нужно — клиент обращается напрямую к `mc.getResourceManager().getResource(modelPath)` (в котором уже смонтирован серверный ресурспак):
- **CherryPizza**: убирает `minecraft:`, `models/item/`, `item/`, `.json` и ищет `Identifier.of("minecraft", "models/item/" + clean + ".json")`.
- **BigCraft**: убирает `minecraft:`, `bcs:`, `models/item/`, `item/`, `.json` и ищет `Identifier.of("bcs", "models/item/" + clean + ".json")`.

### Шаг 3. Разворачиваем цепочку наследования `"parent"` (`ModelUtil.findResolvedModelJson`)
Очень часто конкретный файл (например, скин или броня) содержит только текстуры и ссылку `"parent": "..."`, а сами `"elements"` (`"from"` / `"to"`) лежат в родительском JSON.
Поэтому:
- `ModelUtil.findResolvedModelJson()` ищет `"parent":"..."` по регулярке и догружает родителей глубиной **до 6 уровней** (с защитой от циклов через `Set<String> visited`), склеивая их JSON в одну строку.
- В `GunDetector` и `ItemDetector` используется `resolveParentJson()`, который парсит `"parent"` через `JsonParser` и дополнительно передаёт `parentJson` в `GunType.getByJson(modelJson, parentJson)`.

Все найденные JSON кэшируются (`PlayerTracker.modelCache` до 500 записей, `GunDetector.modelCache` на 5 секунд, `ItemDetector.modelCache` на 5 минут).

---

## 3. Как из JSON и матрицы `ItemDisplayEntity` строится 3D-хитбокс

Этим занимается [`ModelHitboxCalculator`](../../src/main/java/ezdlc/countermine/model/ModelHitboxCalculator.java) и класс [`ModelHitbox`](../../src/main/java/ezdlc/countermine/model/ModelHitbox.java).

### От локального бокса к мировому OBB
Просто взять `from/to` недостаточно — сервер крутит и масштабирует `ItemDisplayEntity` через `Transformation` и `BillboardMode`:

1. **Локальный бокс (`ModelLayerInfo.localBox`)**:
   - Сначала пробует найти самый объёмный `"from"`/`"to"` в JSON (`extractCoreBoxFromModelJson`).
   - Если в JSON нет элементов (например, кастомно запечённая модель), достаёт `ItemRenderState` через `mc.getItemModelManager().updateForNonLivingEntity(...)` и вытаскивает бокс из `BakedQuad` (квады с площадью `>= 70%` от максимальной — `extractCoreBoxFromQuads`).
   - Также из каждого `LayerRenderState` берётся `Transformation` слоя (смещение/поворот/масштаб для конкретного `ItemDisplayContext`, например `HEAD`, `FIXED` и т.д.).
2. **Трансформации сущности**:
   - `resolvePartPos()` — позиция сущности (`getLerpedPos(tickDelta)` при интерполяции).
   - `resolveBillboard()` — поворот в зависимости от `BillboardMode` (`FIXED`, `HORIZONTAL`, `VERTICAL`, `CENTER`).
   - `resolveAffineMatrix()` — интерполированная матрица `DisplayEntity.RenderState.transformation()` (именно там сидят `translation`, `leftRotation`, `scale`, `rightRotation` серверного скина/позы!).
   - Дополнительно умножается на поворот `180°` по оси Y (`RotationAxis.POSITIVE_Y.rotation((float) Math.PI)`) и `layer.transform()`.
3. **Создание `ModelHitbox` (полноценный OBB)**:
   - В `ModelHitbox` сохраняются `localBox`, `transformMatrix` и обратная матрица `inverseTransformMatrix`.
   - Вычисляются 8 мировых углов `corners` и внешний осевой `aabb` (для быстрого broad-phase отсечения).
   - При проверке попадания (`raycast`) или проверке точки (`contains`) луч переводится из мировых координат в локальное пространство через `inverseTransformMatrix` и пересекается с локальным `localBox`. Благодаря этому хитбоксы остаются **точными даже когда игрок наклонён, вертится или бежит под углом**.
   - Для `AutoShoot` метод `generatePoints(count)` строит мультипоинты (центр, грани, углы, промежуточную сетку) с учётом `Settings.onEdge` (коэффициент охвата `0.80` на краях или `0.55` ближе к центру).
