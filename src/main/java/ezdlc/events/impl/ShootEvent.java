package ezdlc.events.impl;

import ezdlc.events.api.events.callables.EventCancellable;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ShootEvent extends EventCancellable {
    private final float yaw;
    private final float pitch;
}
