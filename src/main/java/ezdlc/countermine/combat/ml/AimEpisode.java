package ezdlc.countermine.combat.ml;

import java.util.ArrayList;
import java.util.List;

public final class AimEpisode {
    public static final int FEATURE_DIM = 17;

    public long ts;
    public long sessionId;
    public String gun;
    public String source;
    public float sens;
    public float gcd;
    public long reactionMs;
    public long shotReactionMs;
    public float startYawDiff;
    public float startPitchDiff;
    public float startDist;
    public float shotErrYaw;
    public float shotErrPitch;
    public boolean scoped;
    public List<TickSample> ticks = new ArrayList<>();

    public static final class TickSample {
        public float yawDiff;
        public float pitchDiff;
        public float tVelYaw;
        public float tVelPitch;
        public float dist;
        public float angSize;
        public float prevDYaw;
        public float prevDPitch;
        public float prevAccelYaw;
        public float prevAccelPitch;
        public int idleTicks;
        public float recYaw;
        public float recPitch;
        public float scoped;
        public float phase;
        public int attack;
        public int ticksSinceAttack;
        public float dYaw;
        public float dPitch;
    }
}
