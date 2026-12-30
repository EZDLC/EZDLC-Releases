package ezdlc.events.api.events.callables;

import lombok.Setter;
import ezdlc.events.api.events.Cancellable;
import ezdlc.events.api.events.Event;

@Setter
public abstract class EventCancellable implements Event, Cancellable {

    private boolean cancelled;

    protected EventCancellable() {
    }


    @Override
    public boolean isCancelled() {
        return cancelled;
    }


    @Override
    public void cancel() {
        cancelled = true;
    }
}