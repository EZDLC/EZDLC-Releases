package ezdlc;

import ezdlc.countermine.debuggers.CMDebugger;
import ezdlc.countermine.debuggers.ModelExtraDebugger;
import lombok.Getter;
import net.fabricmc.api.ClientModInitializer;
import ezdlc.discord.DiscordProfileSync;
import ezdlc.manager.Manager;

public class Initialization implements ClientModInitializer {

    @Getter
    private static Initialization instance;

    @Getter
    private Manager manager;

    @Override
    public void onInitializeClient() {
    }

    public void init() {
        instance = this;
        manager = new Manager();
        manager.init();
        DiscordProfileSync.init();

        new CMDebugger();
        new ModelExtraDebugger();
    }
}