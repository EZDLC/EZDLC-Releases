package ezdlc.events.impl;

import ezdlc.events.api.events.Event;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ClickEvent implements Event {
    public enum ClickType {
        ATTACK,
        USE
    }

    private final ClickType type;
    private boolean cancelled = false;

    public ClickEvent(ClickType type) {
        this.type = type;
    }
}