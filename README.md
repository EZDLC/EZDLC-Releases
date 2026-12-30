# EZDLC

Клиент для **Counter-Mine** серверов (**CherryPizza / Counter-Mine 2** и **BigCraft**) под **Minecraft 1.21.11 (Fabric)**.

Теперь проект доступен не только в виде готового билда, но и в открытых исходниках (с документацией для тех, кто хочет изучать устройство клиента и дорабатывать его под себя).

---

## Где скачать

- **Готовый мод (`EZDLC.jar`)** — в разделе [Releases](https://github.com/EZDLC/EZDLC-Releases/releases/latest).
- **Исходный код**:
  - Ветка [`source`](https://github.com/EZDLC/EZDLC-Releases/tree/source) — актуальное дерево исходников и документации прямо на GitHub.
  - Архив `EZDLC-sources.zip` — прикрепляется к последнему релизу при выходе `[Source]`-обновлений.

> В репозитории работает автообновление (`AutoUpdater`), которое автоматически подтягивает свежий `EZDLC.jar` из `latest`-релиза.

---

## Документация для разработчиков

В папке [`docs/`](https://github.com/EZDLC/EZDLC-Releases/tree/source/docs) собраны подробные гайды по внутреннему устройству клиента:

- [Карта проекта и жизненный цикл тика](https://github.com/EZDLC/EZDLC-Releases/blob/source/docs/README.md)
- [BigCraft vs CherryPizza (Counter-Mine 2)](https://github.com/EZDLC/EZDLC-Releases/blob/source/docs/servers/bigcraft-vs-cherrypizza.md) — различия моделей, NBT, команд, фриза раунда, шрифтов и ограничений движения
- [JSON-модели и расчёт 3D-хитбоксов](https://github.com/EZDLC/EZDLC-Releases/blob/source/docs/models/json-models-and-hitboxes.md) — извлечение `modelId` из NBT, цепочки `parent` и OBB-хитбоксы из `ItemDisplayEntity`
- [ESP: детект игроков](https://github.com/EZDLC/EZDLC-Releases/blob/source/docs/detectors/player-detection-and-esp.md) — поиск голов, привязка частей тела (`Head`/`Body`/`Arms`/`Legs`), определение союзников и жив/мёртв
- [Детект оружия, прицела, гранат, бомбы и эффектов](https://github.com/EZDLC/EZDLC-Releases/blob/source/docs/detectors/weapon-and-item-detection.md) — `GunDetector`, `ItemDetector`, `ImageFingerprint` и `EffectTracker`
- [AutoStop и уязвимость нулевого моушена](https://github.com/EZDLC/EZDLC-Releases/blob/source/docs/movement/autostop-and-exploits.md) — режимы `Full`/`Partial`/`Legit`/`LegitPartial`, обнуление скорости и `sendStopPacket()` на CherryPizza
- [Стрельба, пакеты и ротации](https://github.com/EZDLC/EZDLC-Releases/blob/source/docs/combat/shooting-and-rotations.md) — порядок пакетов в тике `1.21.11`, `AngleConnection`, `PenetrationUtil` и встроенные дебаггеры (`CMDebugger`, `ModelExtraDebugger`)

---

## Основные возможности

- **Rage**: `AutoShoot` (`Instant` / `Smooth` / `Neural` ML-ротации, `Silent Aim`, автостоп, автоскоуп, прострел стен), `BackTrack`, `FakeLag`, `AntiAim`, `TickBase`, `PeekAssist`, `Resolver`.
- **Legit**: `AimAssist` (`Smooth` / `Neural` + `ML Reaction`), `TriggerBot`, `NoRecoil` (включая `Silent Control`), `AimRecorder`.
- **Movement**: `AutoStop` (`Full`, `Partial`, `Legit`, `LegitPartial`), `BunnyHop`, `CounterStrafe`, `AutoSprint`, `GuiMove`, `NoSlow`, `Speed`, `Strafe`, `Flight`, `Timer`.
- **Render**: `ESP` (`Corner`, `Chams`, `Skeleton`), `BulletTracer`, `HitCross`, `Arrows`, `RadarHack`, `Tags`, `SoundESP`, `KillDissolve`, `KillWave`, `SkyShader`, `Rain`, `NoRender` (убирает дым/флеш и рисует их границы), `Streamproof`, `ViewModel`, `ClickGUI` в стиле NeverLose.
- **Player & Misc**: `FreeCam`, `FreeLook`, `AntiAFK`, `NoPush`, `AutoAuth`, `FastLatency`, `Spoofer`, `SkinChanger`, `Safe Mode`.

---

## Сборка из исходников

### Требования
- **JDK 21** (например, Eclipse Temurin 21)
- **Minecraft 1.21.11** + **Fabric Loader 0.18.4+** + **Fabric API `0.141.2+1.21.11`**

### Команды сборки

**Windows (PowerShell / CMD):**
```powershell
.\gradlew.bat build
```

**Linux / macOS:**
```bash
chmod +x gradlew
./gradlew build
```

Готовый `.jar` появится в `build/libs/` (обычный файл вида `ezdlc-1.0.jar`, без суффиксов `-dev` и `-sources`).

Для быстрой проверки компиляции без полной упаковки:
```powershell
.\gradlew.bat compileJava --console=plain
```

---

## Публикация релизов и исходников (CI)

В `.github/workflows/release.yml` настроена автоматическая публикация при пуше в `main`:

- **`[Update]`** в сообщении коммита — собирает `EZDLC.jar` и загружает его с `CHANGELOG.md` в `latest`-релиз на `EZDLC/EZDLC-Releases`.
- **`[Source]`** в сообщении коммита — делает всё то же самое **плюс**:
  - собирает чистый архив `EZDLC-sources.zip` (из tracked-файлов без `.github`, сборочного мусора и секретов) и прикрепляет его к релизу;
  - пушит актуальный срез исходников и `docs/` в ветку `source` репозитория `EZDLC/EZDLC-Releases` (без утечки приватной истории коммитов).

## Контакты
- Telegram: [@ez_dlc](https://t.me/ez_dlc)
- Dev: [@murkjava](https://t.me/murkjava)
