# Боевая система, пакеты, ротации и дебаггеры

Этот раздел поможет тем, кто хочет менять `AutoShoot`, `TriggerBot`, `AimAssist`, `AntiAim` или писать свои модули с сайлент-ротациями.

---

## 1. Как на Counter-Mine происходит выстрел (и порядок пакетов в тике)

На Counter-Mine выстрел привязан к ванильному нажатию ЛКМ по блоку/воздуху (`doAttack()`): клиент отправляет `PlayerActionC2SPacket.Action.START_DESTROY_BLOCK` и `HandSwingC2SPacket`, а затем через `abortDelay` тиков отпускает кнопку.

Важно понимать порядок выполнения ванильного тика Minecraft `1.21.11`:
```text
1. handleInputEvents()         -> если нажата атака (KeyBinding.onKeyPressed), вызывается doAttack() -> уходит START_DESTROY_BLOCK
2. ClientPlayerEntity.tick()   -> срабатывает наш TickEvent:
     ├── модули (ShootExecutor, AntiAim и т.д.)
     └── AngleConnection.onTick() -> обновляет activeSmoothPlan и currentAngle
3. sendMovementPackets()       -> отправляет PlayerMoveC2SPacket с углом из AngleConnection.getRotation()
4. ClientTickEndC2SPacket      -> конец тика -> срабатывает наш PostMovementEvent
```

**Ключевая ловушка при доработке**:
Если вы вызываете `KeyBinding.onKeyPressed(mc.options.attackKey)` внутри `PostMovementEvent` (как делает `ShootExecutor.sendShootPackets()`), то сам пакет `START_DESTROY_BLOCK` уйдёт только **в начале следующего тика** (на шаге 1 `handleInputEvents()`).
Поэтому сайлент-ротацию (`holdCount` / `silentHoldTicks`) и паузу `AntiAim` нужно держать **минимум 2 тика** — иначе `ShootExecutor.on(TickEvent)` успеет сбросить `AUTO_SHOOT` прямо перед `sendMovementPackets()` того тика, в котором произошёл выстрел.

---

## 2. Система ротаций (`AngleConnection` и `TaskPriority`)

Весь клиентский сайлент-аим и антиаим централизованы в [`AngleConnection`](../../src/main/java/ezdlc/util/ray/AngleConnection.java).

Миксин [`ClientPlayerEntityMixin`](../../src/main/java/ezdlc/mixin/ClientPlayerEntityMixin.java) подменяет `getYaw()` и `getPitch()` в `sendMovementPackets()` на `AngleConnection.INSTANCE.getRotation()`, а [`ClientConnectionMixin`](../../src/main/java/ezdlc/mixin/ClientConnectionMixin.java) подставляет `currentAngle` в `PlayerInteractItemC2SPacket` (правый клик — например, зум или бросок гранаты).

Приоритеты задач в [`TaskPriority`](../../src/main/java/ezdlc/util/math/TaskPriority.java):
```text
AUTO_SHOOT  (100) — всегда перебивает всё остальное
PEEK_ASSIST (50)
GRENADE_AIM (40)
NO_RECOIL   (30)
ANTI_AIM    (15)
STANDARD    (0)
LOW         (-15)
```

Если задача с меньшим приоритетом вызывает `rotateTo(...)`, пока активна задача с большим приоритетом (`shouldOverride`), она молча игнорируется. Но если более приоритетная задача завершилась или вызвала `removeRotations(priority)`, управление возвращается к камере (или следующему тику `AntiAim`).

---

## 3. Мультипоинты и прострел стен (`PenetrationUtil`)

Класс [`PenetrationUtil`](../../src/main/java/ezdlc/countermine/combat/PenetrationUtil.java) отвечает за выбор лучшей точки попадания на `CMPlayer`:
1. Через `ModelHitboxCalculator` собираются хитбоксы только разрешённых частей тела (`Head`, `Body`, `Arms`, `Legs` из настроек пушки).
2. Для каждой части генерируются точки-кандидаты (`ModelHitbox.generatePoints`) с учётом `Settings.multipointMultiplier` и `Settings.onEdge`.
3. Для каждой точки лучом из глаз считается толщина стен на пути (`getThicknessFast` с шагом `DEFAULT_STEP = 0.02` блока) — прозрачные блоки, стекло, листва, паутина, решётки, лестницы и т.п. отфильтровываются как простреливаемые/неблокирующие.
4. Итоговый скоринг (`scorePoint`) учитывает толщину преграды, приоритет хитбокса (`Settings.hitboxPriority`: `Head > Body > Arms/Legs` и т.д.) и бонус за центр хитбокса (`isCenter`).
5. При включённом `Avoid Edge Peek` отсекаются точки у самых граней хитбокса, торчащие на пару пикселей из-за укрытия.

---

## 4. Встроенные дебаггеры для доработки клиента

Если вы добавляете поддержку нового сервера, новой пушки или чините хитбоксы, в проекте уже есть два мощных дебаггера (команды/флаги в `ezdlc.countermine.debuggers`):

- [`ModelExtraDebugger`](../../src/main/java/ezdlc/countermine/debuggers/ModelExtraDebugger.java) — при активации рисует рамки всех `ItemDisplayEntity` в мире, а по ЛКМ (когда луч попадает в модель) **выводит в чат**:
  - `Model ID` из NBT и полный `Model JSON`;
  - `ItemDisplayContext`, `BillboardMode`, `scale`, количество слоёв, квадов и JSON-элементов;
  - сдвиг визуальной модели от координат сущности (`EntityPos` vs `VisualPos`).
  Идеально, чтобы быстро снять сигнатуру новой пушки или части тела.
- [`CMDebugger`](../../src/main/java/ezdlc/countermine/debuggers/CMDebugger.java) — при включении `showMultipoints` (или `debugJsonPattern`) рисует поверх живых `CMPlayer` все разобранные `ModelHitbox` (цветами по частям: голова, тело, руки, ноги), сгенерированные мультипоинты, лучшую выбранную точку и предикт-позицию.
