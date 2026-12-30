package ezdlc.events.impl;

import ezdlc.events.api.events.Event;
import ezdlc.events.api.events.callables.EventCancellable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import net.minecraft.entity.boss.BossBar;

import java.util.Collection;

@Getter
@AllArgsConstructor
public class BossBarEvent extends EventCancellable {
    private final Collection<BossBar> bossBars;
}
