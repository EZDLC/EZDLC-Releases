package ezdlc.events.impl;

import ezdlc.events.api.events.callables.EventCancellable;
import ezdlc.util.ray.Angle;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

@Getter
@Setter
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CameraEvent extends EventCancellable {
    boolean cameraClip;
    float distance;
    float yOffset;
    Angle angle;
}
