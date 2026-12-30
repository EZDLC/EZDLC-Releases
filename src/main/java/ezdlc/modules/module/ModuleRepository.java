package ezdlc.modules.module;

import ezdlc.modules.impl.legit.aimassist.AimAssist;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.modules.impl.legit.*;
import ezdlc.modules.impl.misc.*;
import ezdlc.modules.impl.movement.*;
import ezdlc.modules.impl.player.*;
import ezdlc.modules.impl.rage.*;
import ezdlc.modules.impl.rage.resolver.Resolver;
import ezdlc.modules.impl.render.*;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ModuleRepository {
    List<ModuleStructure> moduleStructures = new ArrayList<>();
    List<ModuleStructure> hiddenModules = new ArrayList<>();
    Set<Class<? extends ModuleStructure>> registeredClasses = new HashSet<>();

    public void setup() {
        DiscordRPC rpc = new DiscordRPC();

        builder()
                // Rage
                //.add(new AnimBreaker()) // fixed
                .add(new AntiAim())
                .add(new AutoShoot())
                .add(new BackTrack())
                .add(new FakeLag())
                .add(new PeekAssist())
                .add(new TickBase())
                //.add(new GrenadeAim())
                // Legit
                .add(new AimAssist())
                .add(new AimRecorder())
                .add(new NoRecoil())
                .add(new TriggerBot())
                // Movement
                .add(new AutoSprint())
                .add(new BunnyHop())
                .add(new CounterStrafe())
                .add(new Flight())
                .add(new GuiMove())
                .add(new NoSlow())
                .add(new Speed())
                .add(new Strafe())
                .add(new Timer())
                // Player
                .add(new AntiAFK())
                .add(new FreeCam())
                .add(new FreeLook())
                .add(new NoPush())
                // Render
                .add(new Ambience())
                .add(new Arrows())
                .add(new AspectRatio())
                .add(new BulletTracer())
                .add(new CameraSettings())
                .add(new Crosshair())
                .add(new CustomFog())
                .add(new FullBright())
                .add(new ShaderHands())
                .add(new FireHands())
                .add(new GlowHands())
                .add(new ItemHelper())
                .add(new HitCross())
                .add(new KillWave())
                .add(new KillDissolve())
                .add(new HUD())
                .add(new JumpCircle())
                .add(new KillFlash())
                .add(new KillZoom())
                .add(new NoRender())
                .add(new Particles())
                .add(new RadarHack())
                .add(new ScopeZoom())
                .add(new Saturation())
                .add(new SkyShader())
                .add(new SmoothAnimations())
                .add(new SmoothCamera())
                .add(new SoundESP())
                .add(new Trails())
                .add(new ViewModel())
                .add(new ESP())
                .add(new FlashTimer())
                .add(new Tags())
                .add(new WorldParticles())
                .add(new Rain())
                .add(new WallThickness())
                // Misc
                .add(new AntiCrash())
                .add(new AutoAuth())
                .add(new DeathExcuse())
                .add(rpc)
                .add(new FastLatency())
                .add(new KillInsults())
                .add(new NameProtect())
                .add(new ShootSound())
                .add(new Resolver())
                .add(new Settings())
                .add(new Spoofer())
                .add(new Streamproof())
                .add(new TrashTalk())
                .add(new ToxicBot())
        ;
    }

    public ModuleBuilder builder() {
        return new ModuleBuilder(this);
    }

    void registerModule(ModuleStructure module, boolean hidden) {
        Class<? extends ModuleStructure> clazz = module.getClass();
        if (registeredClasses.contains(clazz)) {
            throw new DuplicateModuleException(clazz.getSimpleName());
        }
        registeredClasses.add(clazz);
        if (hidden) {
            hiddenModules.add(module);
            module.setState(true);
        } else {
            moduleStructures.add(module);
        }
    }

    public List<ModuleStructure> modules() {
        return moduleStructures;
    }

    public List<ModuleStructure> hiddenModules() {
        return hiddenModules;
    }

    public List<ModuleStructure> allModules() {
        List<ModuleStructure> all = new ArrayList<>(moduleStructures);
        all.addAll(hiddenModules);
        return all;
    }
}