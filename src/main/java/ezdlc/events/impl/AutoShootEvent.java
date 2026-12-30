package ezdlc.events.impl;

import ezdlc.countermine.core.CMPlayer;
import ezdlc.events.api.events.Event;
import lombok.AllArgsConstructor;
import lombok.Getter;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

@Getter
@AllArgsConstructor
public class AutoShootEvent implements Event {
    @Nullable private CMPlayer target;
    @Nullable private Box headBox;
    @Nullable private Box bodyBox;
    private boolean auto;
}
