package ezdlc.util.config.impl;

import ezdlc.util.config.impl.consolelogger.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class ConfigFileHandler {

    private final ReentrantReadWriteLock lock;

    public ConfigFileHandler() {
        this.lock = new ReentrantReadWriteLock();
    }

    public void createDirectories() {
        try {
            Files.createDirectories(ConfigPath.getConfigDirectory());
        } catch (IOException e) {
            Logger.error("AutoConfiguration: Failed to create directories!");
        }
    }

    public boolean write(String content) {
        return write(ConfigPath.getConfigFile(), content);
    }

    public boolean write(Path targetFile, String content) {
        lock.writeLock().lock();
        Path tempFile = targetFile.resolveSibling(targetFile.getFileName() + ".tmp");
        try {
            Path parent = targetFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }

            Files.writeString(tempFile, content, StandardCharsets.UTF_8);
            try {
                Files.move(tempFile, targetFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempFile, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }

            return true;
        } catch (IOException e) {
            Logger.error("AutoConfiguration: Write failed! " + e.getMessage());
            return false;
        } finally {
            try {
                Files.deleteIfExists(tempFile);
            } catch (IOException ignored) {
            }
            lock.writeLock().unlock();
        }
    }

    public String read() {
        return read(ConfigPath.getConfigFile());
    }

    public String read(Path sourceFile) {
        lock.readLock().lock();
        try {
            if (!Files.exists(sourceFile)) {
                return null;
            }

            return Files.readString(sourceFile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            Logger.error("AutoConfiguration: Read failed! " + e.getMessage());
            return null;
        } finally {
            lock.readLock().unlock();
        }
    }

    public boolean exists() {
        return Files.exists(ConfigPath.getConfigFile());
    }
}