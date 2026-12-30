package ezdlc.events.impl;

import lombok.AllArgsConstructor;
import lombok.Getter;
import ezdlc.events.api.events.Event;

@Getter
@AllArgsConstructor
public class RotationUpdateEvent implements Event {
    byte type;
}
