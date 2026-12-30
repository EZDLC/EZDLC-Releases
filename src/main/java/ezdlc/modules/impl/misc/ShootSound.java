package ezdlc.modules.impl.misc;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.HitEvent;
import ezdlc.events.impl.KillEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.ButtonSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.sounds.SoundManager;

import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public class ShootSound extends ModuleStructure {
    public static ShootSound getInstance() {
        return Instance.get(ShootSound.class);
    }

    private final Random random = ThreadLocalRandom.current();

    SelectSetting hitSound = new SelectSetting("Hit Sound", "Sound played when hitting a target")
            .value("None", "Among Us", "Belfry", "Bonk", "Bubble", "Nya", "Rust Headshot", "Crime", "CS Headshot", "Metallic", "Moan")
            .selected("Metallic");

    SelectSetting killSound = new SelectSetting("Kill Sound", "Sound played when killing a target")
            .value("None", "Among Us", "Belfry", "Bonk", "Bubble", "Nya", "Rust Headshot", "Crime", "CS Headshot", "Metallic", "Moan")
            .selected("Rust Headshot");

    SliderSettings hitVolume = new SliderSettings("Hit Volume", "Насколько звук будет громким")
            .setMin(0.1f)
            .setMax(5.0f)
            .setValue(1.0f);

    SliderSettings killVolume = new SliderSettings("Kill Volume", "Насколько звук будет громким")
            .setMin(0.1f)
            .setMax(5.0f)
            .setValue(1.0f);

    ButtonSetting buttonHit = new ButtonSetting("Listen Hit", "Preview the selected hit sound")
            .setButtonName("Hit")
            .setRunnable(() -> playSound(hitSound, hitVolume));

    ButtonSetting buttonKill = new ButtonSetting("Listen Kill", "Preview the selected kill sound")
            .setButtonName("Kill")
            .setRunnable(() -> playSound(killSound, killVolume));

    private int hitTicks = 0;

    public ShootSound() {
        super("ShootSound", "Plays custom sounds on hit and kill", ModuleCategory.MISC);
        settings(
                new SeparatorSetting("Sounds"),
                hitSound, killSound,
                new SeparatorSetting("Volume"),
                hitVolume, killVolume,
                new SeparatorSetting("Listen"),
                buttonHit, buttonKill
        );
    }

    @EventHandler
    public void on(TickEvent e) {
        if (hitTicks > 0 && --hitTicks <= 0) {
            playSound(hitSound, hitVolume);
        }
    }

    @EventHandler
    public void on(HitEvent e) {
        hitTicks = 3;
    }

    @EventHandler
    public void on(KillEvent e) {
        if (!isState()) return;
        hitTicks = 0;
        playSound(killSound, killVolume);
    }

    private void playSound(SelectSetting setting, SliderSettings volume) {
        switch (setting.getSelected()) {
            case "None" -> {}
            case "Among Us" -> SoundManager.playSound(SoundManager.AMONGUS_KILL, volume.getValue(), 1);
            case "Belfry" -> SoundManager.playSound(SoundManager.KOLOKOLNIA, volume.getValue(), 1);
            case "Bonk" -> SoundManager.playSound(SoundManager.BONK, volume.getValue(), 1);
            case "Bubble" -> SoundManager.playSound(SoundManager.BUBBLE, volume.getValue(), 1);
            case "Nya" -> SoundManager.playSound(SoundManager.NYA, volume.getValue(), 1);
            case "Rust Headshot" -> SoundManager.playSound(SoundManager.RUST_HEADSHOT, volume.getValue(), 1);
            case "Crime" -> SoundManager.playSound(SoundManager.CRIME, volume.getValue(), 1);
            case "CS Headshot" -> SoundManager.playSound(SoundManager.CS_HEADSHOT, volume.getValue(), 1);
            case "Metallic" -> SoundManager.playSound(SoundManager.METALLIC, volume.getValue(), 1);
            case "Moan" -> {
                switch (random.nextInt(0, 4)) {
                    case 0 -> SoundManager.playSound(SoundManager.MOAN1, volume.getValue(), 1);
                    case 1 -> SoundManager.playSound(SoundManager.MOAN2, volume.getValue(), 1);
                    case 2 -> SoundManager.playSound(SoundManager.MOAN3, volume.getValue(), 1);
                    case 3 -> SoundManager.playSound(SoundManager.MOAN4, volume.getValue(), 1);
                }
            }
        }
    }
}
