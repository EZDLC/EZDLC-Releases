package ezdlc.manager;

import ezdlc.countermine.combat.ml.NeuroTrainingSession;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.trackers.EffectTracker;
import ezdlc.countermine.trackers.item.ItemDetector;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.server.ServerManager;
import ezdlc.util.move.AutoStop;
import ezdlc.modules.impl.rage.autoshoot.ShootExecutor;
import lombok.Getter;
import ezdlc.client.draggables.HudManager;
import ezdlc.command.CommandManager;
import ezdlc.modules.module.*;
import ezdlc.screens.clickgui.ClickGui;
import ezdlc.util.config.ConfigSystem;
import ezdlc.util.config.impl.bind.BindConfig;
import ezdlc.util.config.impl.blockesp.BlockESPConfig;
import ezdlc.util.config.impl.friend.FriendConfig;
import ezdlc.util.config.impl.prefix.PrefixConfig;
import ezdlc.util.config.impl.proxy.ProxyConfig;
import ezdlc.util.config.impl.staff.StaffConfig;
import ezdlc.util.modules.ModuleProvider;
import ezdlc.util.modules.ModuleSwitcher;
import ezdlc.util.render.shader.RenderCore;
import ezdlc.util.render.shader.Scissor;
import ezdlc.util.render.font.FontInitializer;
import ezdlc.util.repository.macro.MacroRepository;
import ezdlc.util.repository.way.WayRepository;
import ezdlc.util.tps.TPSCalculate;

@Getter
public class Manager {
    private RenderCore renderCore;
    private Scissor scissor;
    private ModuleProvider moduleProvider;
    private ModuleRepository moduleRepository;
    private ModuleSwitcher moduleSwitcher;
    private ClickGui clickGui;
    private ConfigSystem configSystem;
    private CommandManager commandManager;
    private TPSCalculate tpsCalculate;
    private HudManager hudManager = new HudManager();

    private CMData cmData;
    private ServerManager serverManager;
    public ShootExecutor ShootExecutor;
    private ItemDetector itemDetector;
    private GunDetector gunDetector;
    private EffectTracker effectTracker;

    public void init() {
        ezdlc.util.config.impl.ConfigPath.init();
        MacroRepository.getInstance().init();
        WayRepository.getInstance().init();
        BlockESPConfig.getInstance().load();
        FriendConfig.getInstance().load();
        PrefixConfig.getInstance().load();
        StaffConfig.getInstance().load();
        ezdlc.util.config.impl.toxic.ToxicConfig.getInstance().load();
        ProxyConfig.getInstance().load();
        ezdlc.util.config.impl.account.AccountConfig.getInstance().load();
        BindConfig.getInstance();

        FontInitializer.register();

        tpsCalculate = new TPSCalculate();

        clickGui = ClickGui.INSTANCE;
        renderCore = new RenderCore();
        scissor = new Scissor();
        hudManager = new HudManager();
        hudManager.initElements();

        cmData = new CMData();
        serverManager = cmData.getServerManager();
        ShootExecutor = new ShootExecutor();
        AutoStop.getInstance().init();
        NeuroTrainingSession.getInstance().init();
        itemDetector = new ItemDetector();
        gunDetector = new GunDetector();
        effectTracker = new EffectTracker();
        ezdlc.countermine.skinchanger.SkinChanger.getInstance().loadConfig();

        moduleRepository = new ModuleRepository();
        moduleRepository.setup();
        moduleProvider = new ModuleProvider(moduleRepository.modules());
        moduleSwitcher = new ModuleSwitcher(moduleRepository.modules());
        configSystem = new ConfigSystem();
        configSystem.init();
        ezdlc.util.render.UiScaleManager.syncFromSettings();
        commandManager = new CommandManager();
        commandManager.init();

        ClickGui.INSTANCE.initModules();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            ShootExecutor.shutdown();
        }));
    }
}