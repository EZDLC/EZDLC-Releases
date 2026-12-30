package ezdlc.events.impl;

import ezdlc.events.api.events.Event;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class InputEventSecond implements Event {
    private float forward;
    private float strafe;
    private boolean jump;
    private boolean sneak;
    private boolean sprint;
}
