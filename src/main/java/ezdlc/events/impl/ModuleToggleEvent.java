package ezdlc.events.impl;

import lombok.AllArgsConstructor;
import lombok.Getter;
import ezdlc.events.api.events.Event;
import ezdlc.modules.module.ModuleStructure;

@Getter
@AllArgsConstructor
public class ModuleToggleEvent implements Event {
    private final ModuleStructure module;
    private final boolean enabled;
}