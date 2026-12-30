package ezdlc.modules.impl.misc;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.ChatReceiveEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.category.ModuleSubcategory;
import ezdlc.modules.module.setting.implement.RangeSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.TextSetting;
import ezdlc.util.Instance;
import ezdlc.util.config.impl.auth.AutoAuthStorage;

import java.security.SecureRandom;
import java.util.Locale;

public final class AutoAuth extends ModuleStructure {
    public static AutoAuth getInstance() {
        return Instance.get(AutoAuth.class);
    }

    private static final String PASSWORD_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final long TRIGGER_COOLDOWN_MS = 2000L;
    private static final SecureRandom RANDOM = new SecureRandom();

    public final SelectSetting passwordMode = new SelectSetting("Password Mode", "Use custom password or generate random")
            .value("Random", "Custom")
            .selected("Random");

    public final TextSetting customPassword = new TextSetting("Password", "Custom password for registration and login")
            .setText("")
            .spoiler(true)
            .visible(() -> passwordMode.isSelected("Custom"));

    public final RangeSetting randomLength = new RangeSetting("Random Length", "Random password length (min/max)")
            .range(6, 32)
            .rangeValues(10, 16)
            .visible(() -> passwordMode.isSelected("Random"));

    private String pendingCommand = null;
    private String lastSentCommand = null;
    private int delayTicks = -1;
    private long lastTriggerTime = 0;
    private long lastSentTime = 0;

    public AutoAuth() {
        super("AutoAuth", "Automatically registers and logs in on bigcraft.pro", ModuleCategory.MISC);
        setSubcategory(ModuleSubcategory.MISC_CHAT);
        settings(passwordMode, customPassword, randomLength);
    }

    @Override
    public void deactivate() {
        pendingCommand = null;
        lastSentCommand = null;
        delayTicks = -1;
        lastSentTime = 0;
    }

    @EventHandler
    public void onChatReceive(ChatReceiveEvent event) {
        if (!isState() || mc.player == null || mc.player.networkHandler == null) return;

        String raw = event.getMessage();
        if (raw == null || raw.isEmpty()) return;

        String clean = stripFormatting(raw).toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();

        if (clean.contains("подождите перед использованием команды")) {
            if (lastSentCommand != null && now - lastSentTime <= 5000L && pendingCommand == null) {
                int retryTicks = 60 + RANDOM.nextInt(41);
                queueCommand(lastSentCommand, now, retryTicks);
            }
            return;
        }

        if (now - lastTriggerTime < TRIGGER_COOLDOWN_MS) return;

        if (isRegisterTrigger(clean)) {
            String nick = getRealNick();
            String password = resolveRegisterPassword();
            AutoAuthStorage.getInstance().setPassword(nick, password);
            String cmd = "reg " + password;
            queueCommand(cmd, now, humanDelayTicks(cmd));
            return;
        }

        if (isLoginTrigger(clean)) {
            String nick = getRealNick();
            String password = AutoAuthStorage.getInstance().getPassword(nick);
            if ((password == null || password.isEmpty()) && passwordMode.isSelected("Custom")) {
                String custom = customPassword.getText();
                if (custom != null && !custom.isBlank()) {
                    password = custom.trim();
                }
            }
            if (password != null && !password.isEmpty()) {
                String cmd = "login " + password;
                queueCommand(cmd, now, humanDelayTicks(cmd));
            }
        }
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (!isState() || mc.player == null || mc.player.networkHandler == null) return;

        if (pendingCommand != null && delayTicks >= 0) {
            if (--delayTicks <= 0) {
                mc.player.networkHandler.sendChatCommand(pendingCommand);
                lastSentCommand = pendingCommand;
                lastSentTime = System.currentTimeMillis();
                pendingCommand = null;
                delayTicks = -1;
            }
        }
    }

    private void queueCommand(String command, long now, int ticks) {
        pendingCommand = command;
        delayTicks = ticks;
        lastTriggerTime = now;
    }

    private static int humanDelayTicks(String command) {
        int reactionTicks = 12 + RANDOM.nextInt(11);
        int typingTicks = command.length() * 2 + RANDOM.nextInt(Math.max(1, command.length()));
        return reactionTicks + typingTicks;
    }

    private String getRealNick() {
        if (mc.player != null && mc.player.getGameProfile() != null) {
            String profileName = mc.player.getGameProfile().name();
            if (profileName != null && !profileName.isEmpty()) {
                return profileName;
            }
        }
        return mc.getSession() != null ? mc.getSession().getUsername() : "";
    }

    private String resolveRegisterPassword() {
        if (passwordMode.isSelected("Custom")) {
            String custom = customPassword.getText();
            if (custom != null && !custom.isBlank()) {
                return custom.trim();
            }
        }
        int min = Math.max(4, randomLength.getMinInt());
        int max = Math.max(min, randomLength.getMaxInt());
        int length = min == max ? min : min + RANDOM.nextInt(max - min + 1);
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(PASSWORD_CHARS.charAt(RANDOM.nextInt(PASSWORD_CHARS.length())));
        }
        return sb.toString();
    }

    private static boolean isRegisterTrigger(String text) {
        return text.contains("придуймате пароль и зарегистрируйте аккаунт")
                || text.contains("придумайте пароль и зарегистрируйте аккаунт")
                || text.contains("/reg [пароль]");
    }

    private static boolean isLoginTrigger(String text) {
        return text.contains("введите пароль от аккаунта")
                || text.contains("/login [пароль]");
    }

    private static String stripFormatting(String input) {
        return input.replaceAll("(?i)[§&][0-9a-fk-or]", "");
    }
}
