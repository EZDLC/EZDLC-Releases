package ezdlc.util.math;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Getter
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public enum TaskPriority {
    AUTO_SHOOT(100),
    PEEK_ASSIST(50),
    GRENADE_AIM(40),
    NO_RECOIL(30),
    ANTI_AIM(15),
    STANDARD(0),
    LOW(-15);

    int priority;
}

