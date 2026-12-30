package ezdlc.events.impl;

import ezdlc.countermine.core.CMPlayer;
import ezdlc.events.api.events.Event;
import org.jetbrains.annotations.Nullable;

public record HitEvent(@Nullable CMPlayer target) implements Event {
}
