package ezdlc.modules.impl.misc;

import com.ferra13671.discordipc.DiscordIPC;
import com.ferra13671.discordipc.activity.Button;
import ezdlc.UserProfile;
import ezdlc.events.impl.FirstLaunchEvent;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.GlobalTickEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.TextSetting;
import ezdlc.util.Instance;

import java.util.Set;

public class DiscordRPC extends ModuleStructure {

    public static DiscordRPC getInstance() {
        return Instance.get(DiscordRPC.class);
    }

    private static final long APP_ID = 1494060804100849825L;

    private static final Set<String> DEV_IDS = Set.of(
            "976049389980241951",
            "640829107768262672"
    );

    private static final Set<String> TESTER_IDS = Set.of(
            "1156263618896220210"
    );

    private final DiscordIPC ipc = new DiscordIPC();
    private long activityStartMs = 0L;
    private long lastUpdateMs = 0L;

    public DiscordRPC() {
        super("DiscordRPC", "Displays client activity in Discord Rich Presence", ModuleCategory.MISC);
        setUnregisterEvents(false);
    }

    @EventHandler
    public void on(FirstLaunchEvent e) {
        setState(true);
    }

    @Override
    public void activate() {
        show();
    }

    public void show() {
        if (!isState()) return;

        activityStartMs = System.currentTimeMillis();
        lastUpdateMs = 0L;
        ipc.setOnReady(this::updatePresence);
        if (!ipc.start(APP_ID)) {
            setState(false);
        }
    }

    @Override
    public void deactivate() {
        ipc.stop();
    }

    @EventHandler
    public void on(GlobalTickEvent e) {
        long now = System.currentTimeMillis();
        if (now - lastUpdateMs < 5000) return;

        String role = UserProfile.getInstance().profile("role");
        if (role == null || role.isEmpty() || role.equals("Unknown")) {
            UserProfile.getInstance().set("role", resolveRole());
        }

        if (isState()) {
            lastUpdateMs = now;
            updatePresence();
        } else {
            if (ipc.isConnected()) ipc.stop();
        }
    }

    public static String resolveRole() {
        String id = UserProfile.getInstance().profile("id");
        if (id == null) return "Unresolved";

        if (DEV_IDS.contains(id)) return "Dev";
        if (TESTER_IDS.contains(id)) return "Tester";
        else return "User";
    }

    private String resolveAction() {
        if (mc.player == null || mc.world == null) {
            return "In Main Menu";
        }

        return "In Game";
    }

    private void updatePresence() {
        com.ferra13671.discordipc.IPCUser user = ipc.getUser();
        if (user != null) {
            if (user.username() != null && !user.username().isEmpty()) {
                UserProfile.getInstance().set("username", user.username());
            }
            if (user.id() != null && !user.id().isEmpty()) {
                UserProfile.getInstance().set("id", user.id());
            }
        }

        long startTimeSeconds = (activityStartMs > 0 ? activityStartMs : System.currentTimeMillis()) / 1000L;

        ipc.updateActivity(activityInfo ->
                activityInfo
                        .withDetails("Role: " + resolveRole())
                        .withState(resolveAction())
                        .withLargeImage("image0")
                        .withLargeText("EZDLC")
                        .withStartTime(startTimeSeconds)
                        .withButton1(new Button("Telegram", "https://t.me/ez_dlc"))
                        .withButton2(new Button("Developer", "https://t.me/murkjava"))
        );
    }
}
