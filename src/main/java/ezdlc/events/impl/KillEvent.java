package ezdlc.events.impl;

import ezdlc.countermine.core.CMPlayer;
import ezdlc.events.api.events.Event;

public record KillEvent(CMPlayer target) implements Event {
}
