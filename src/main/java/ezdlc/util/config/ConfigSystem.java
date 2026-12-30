package ezdlc.util.config;

import ezdlc.events.api.EventManager;
import ezdlc.events.impl.FirstLaunchEvent;
import ezdlc.screens.hud.Notifications;
import ezdlc.util.config.impl.ConfigFileHandler;
import ezdlc.util.config.impl.ConfigPath;
import ezdlc.util.config.impl.ConfigSerializer;
import ezdlc.util.config.impl.autosaver.ConfigAutoSaver;
import ezdlc.util.config.impl.consolelogger.Logger;
import lombok.Getter;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

public class ConfigSystem {

    public static final String SENSITIVE_DATA_WARNING =
            "Внимание: при распространении конфига личные данные из ToxicBot и AutoAuth могут быть переданы третьим лицам!";

    @Getter
    private static ConfigSystem instance;

    private final ConfigSerializer serializer;
    private final ConfigFileHandler fileHandler;
    private final ConfigAutoSaver autoSaver;
    private final AtomicBoolean initialized;
    private final AtomicBoolean saving;
    private final ReentrantLock ioLock;

    public ConfigSystem() {
        instance = this;
        this.serializer = new ConfigSerializer();
        this.fileHandler = new ConfigFileHandler();
        this.autoSaver = new ConfigAutoSaver(this::save);
        this.initialized = new AtomicBoolean(false);
        this.saving = new AtomicBoolean(false);
        this.ioLock = new ReentrantLock();
    }

    public static void notifySensitiveDataWarning() {
        Notifications notifications = Notifications.getInstance();
        if (notifications != null) {
            notifications.addNotification(SENSITIVE_DATA_WARNING, 5500L, 0xFFFFB84D);
        }
    }

    public void init() {
        if (initialized.compareAndSet(false, true)) {
            ConfigPath.init();
            fileHandler.createDirectories();
            serializer.captureDefaults();
            load();
            autoSaver.start();
            registerShutdownHook();
            Logger.success("AutoConfiguration: System initialized!");
        }
    }

    private void registerShutdownHook() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            Logger.info("AutoConfiguration: Shutdown detected, saving...");
            shutdown();
        }, "EZDLC-ConfigShutdown"));
    }

    public boolean save() {
        if (!initialized.get()) {
            return false;
        }
        ioLock.lock();
        saving.set(true);
        try {
            String data = serializer.serialize();
            boolean success = fileHandler.write(data);
            if (success) {
                Logger.success("AutoConfiguration: autoconfig.json saved successfully!");
            } else {
                Logger.error("AutoConfiguration: autoconfig.json save failed!");
            }
            ezdlc.util.config.impl.drag.DragConfig.getInstance().save();
            return success;
        } catch (Exception e) {
            Logger.error("AutoConfiguration: Save error! " + e.getMessage());
            return false;
        } finally {
            saving.set(false);
            ioLock.unlock();
        }
    }

    public boolean saveTo(Path targetFile) {
        if (!initialized.get() || targetFile == null) {
            return false;
        }
        ioLock.lock();
        saving.set(true);
        try {
            String data = serializer.serialize();
            boolean autoSaved = fileHandler.write(data);
            boolean targetSaved = fileHandler.write(targetFile, data);
            ezdlc.util.config.impl.drag.DragConfig.getInstance().save();
            if (autoSaved && targetSaved) {
                Logger.success("AutoConfiguration: Config saved to " + targetFile.getFileName());
            } else {
                Logger.error("AutoConfiguration: Config save failed for " + targetFile.getFileName());
            }
            return targetSaved;
        } catch (Exception e) {
            Logger.error("AutoConfiguration: Save error! " + e.getMessage());
            return false;
        } finally {
            saving.set(false);
            ioLock.unlock();
        }
    }

    public CompletableFuture<Void> saveAsync() {
        return CompletableFuture.runAsync(this::save);
    }

    public boolean load() {
        ioLock.lock();
        try {
            if (!fileHandler.exists()) {
                Logger.info("AutoConfiguration: No config found, creating new...");
                save();
                EventManager.callEvent(new FirstLaunchEvent());
                return true;
            }

            String data = fileHandler.read();
            if (data != null && !data.isEmpty()) {
                boolean ok = serializer.deserialize(data);
                if (ok) {
                    Logger.success("AutoConfiguration: autoconfig.json loaded successfully!");
                }
                return ok;
            }
            return false;
        } catch (Exception e) {
            Logger.error("AutoConfiguration: Load error! " + e.getMessage());
            return false;
        } finally {
            ioLock.unlock();
        }
    }

    public boolean loadFrom(Path sourceFile) {
        if (!initialized.get() || sourceFile == null) {
            return false;
        }
        ioLock.lock();
        try {
            String data = fileHandler.read(sourceFile);
            if (data == null || data.isEmpty()) {
                return false;
            }
            if (!serializer.deserialize(data)) {
                return false;
            }
            fileHandler.write(data);
            Logger.success("AutoConfiguration: Loaded config from " + sourceFile.getFileName());
            return true;
        } catch (Exception e) {
            Logger.error("AutoConfiguration: Load error! " + e.getMessage());
            return false;
        } finally {
            ioLock.unlock();
        }
    }

    public void shutdown() {
        if (!initialized.get()) {
            return;
        }
        autoSaver.shutdown();
        save();
        Logger.success("AutoConfiguration: Shutdown complete!");
    }

    public void reload() {
        load();
        Logger.success("AutoConfiguration: Config reloaded!");
    }

    public boolean isInitialized() {
        return initialized.get();
    }

    public boolean isSaving() {
        return saving.get();
    }

    public ConfigAutoSaver getAutoSaver() {
        return autoSaver;
    }
}