package ezdlc.util;

import lombok.experimental.UtilityClass;
import ezdlc.Initialization;
import ezdlc.modules.module.ModuleStructure;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@UtilityClass
public class Instance {
    private final ConcurrentMap<Class<? extends ModuleStructure>, ModuleStructure> instanceModules = new ConcurrentHashMap<>();

    public @Nullable <T extends ModuleStructure> T get(Class<T> clazz) {
        try {
            return clazz.cast(instanceModules.computeIfAbsent(clazz, instance -> Initialization.getInstance().getManager().getModuleProvider().get(instance)));
        } catch (Exception ex) {
            return null;
        }
    }

    public <T extends ModuleStructure> T get(String module) {
        return Initialization.getInstance().getManager().getModuleProvider().get(module);
    }
}
