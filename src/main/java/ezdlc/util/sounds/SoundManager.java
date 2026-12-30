package ezdlc.util.sounds;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.FieldDefaults;
import lombok.experimental.UtilityClass;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import ezdlc.IMinecraft;
import ezdlc.util.string.PlayerInteractionHelper;

@Setter
@Getter
@UtilityClass
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SoundManager implements IMinecraft {
    public SoundEvent ACCOUNT_SWITCH = SoundEvent.of(Identifier.of("ezdlc:account_switch"));
    public SoundEvent SLIDER = SoundEvent.of(Identifier.of("ezdlc:slider"));

    public SoundEvent AMONGUS_KILL = SoundEvent.of(Identifier.of("ezdlc:amongus_kill"));
    public SoundEvent KOLOKOLNIA = SoundEvent.of(Identifier.of("ezdlc:kolokolnia"));
    public SoundEvent BONK = SoundEvent.of(Identifier.of("ezdlc:bonk"));
    public SoundEvent BUBBLE = SoundEvent.of(Identifier.of("ezdlc:bubble"));
    public SoundEvent NYA = SoundEvent.of(Identifier.of("ezdlc:nya"));
    public SoundEvent OFF = SoundEvent.of(Identifier.of("ezdlc:off"));
    public SoundEvent ON = SoundEvent.of(Identifier.of("ezdlc:on"));
    public SoundEvent RUST_HEADSHOT = SoundEvent.of(Identifier.of("ezdlc:rust_headshot"));
    public SoundEvent CRIME = SoundEvent.of(Identifier.of("ezdlc:crime"));
    public SoundEvent CS_HEADSHOT = SoundEvent.of(Identifier.of("ezdlc:cs_headshot"));
    public SoundEvent METALLIC = SoundEvent.of(Identifier.of("ezdlc:metallic"));
    public SoundEvent MOAN1 = SoundEvent.of(Identifier.of("ezdlc:moan1"));
    public SoundEvent MOAN2 = SoundEvent.of(Identifier.of("ezdlc:moan2"));
    public SoundEvent MOAN3 = SoundEvent.of(Identifier.of("ezdlc:moan3"));
    public SoundEvent MOAN4 = SoundEvent.of(Identifier.of("ezdlc:moan4"));
    public SoundEvent WELCOME = SoundEvent.of(Identifier.of("ezdlc:welcome"));
    public SoundEvent DENIED = SoundEvent.of(Identifier.of("ezdlc:denied"));

    public void init() {
        Registry.register(Registries.SOUND_EVENT, ACCOUNT_SWITCH.id(), ACCOUNT_SWITCH);
        Registry.register(Registries.SOUND_EVENT, SLIDER.id(), SLIDER);

        Registry.register(Registries.SOUND_EVENT, AMONGUS_KILL.id(), AMONGUS_KILL);
        Registry.register(Registries.SOUND_EVENT, KOLOKOLNIA.id(), KOLOKOLNIA);
        Registry.register(Registries.SOUND_EVENT, BONK.id(), BONK);
        Registry.register(Registries.SOUND_EVENT, BUBBLE.id(), BUBBLE);
        Registry.register(Registries.SOUND_EVENT, NYA.id(), NYA);
        Registry.register(Registries.SOUND_EVENT, OFF.id(), OFF);
        Registry.register(Registries.SOUND_EVENT, ON.id(), ON);
        Registry.register(Registries.SOUND_EVENT, RUST_HEADSHOT.id(), RUST_HEADSHOT);
        Registry.register(Registries.SOUND_EVENT, CRIME.id(), CRIME);
        Registry.register(Registries.SOUND_EVENT, CS_HEADSHOT.id(), CS_HEADSHOT);
        Registry.register(Registries.SOUND_EVENT, METALLIC.id(), METALLIC);
        Registry.register(Registries.SOUND_EVENT, MOAN1.id(), MOAN1);
        Registry.register(Registries.SOUND_EVENT, MOAN2.id(), MOAN2);
        Registry.register(Registries.SOUND_EVENT, MOAN3.id(), MOAN3);
        Registry.register(Registries.SOUND_EVENT, MOAN4.id(), MOAN4);
        Registry.register(Registries.SOUND_EVENT, WELCOME.id(), WELCOME);
        Registry.register(Registries.SOUND_EVENT, DENIED.id(), DENIED);
    }

    public void playSound(SoundEvent sound) {
        playSound(sound, 1, 1);
    }

    public void playSound(SoundEvent sound, float volume, float pitch) {
        if (!PlayerInteractionHelper.nullCheck()) {
            mc.world.playSound(mc.player, mc.player.getBlockPos(), sound, SoundCategory.UI, volume, pitch);
        }
    }

    public void playSoundDirect(SoundEvent sound, float volume, float pitch) {
        mc.getSoundManager().play(PositionedSoundInstance.ui(sound, pitch, volume));
    }
}