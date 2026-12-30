package ezdlc.countermine.trackers;

import ezdlc.Initialization;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;

public class ShootHandler {
    private static final long AUTO_COOLDOWN_MS = 65;
    private static final long SEMI_COOLDOWN_MS = 250;

    public boolean shouldShoot(long lastShootPress) {
        GunDetector gunDetector = Initialization.getInstance().getManager().getGunDetector();
        GunType currentGun = gunDetector.getCurrentGun();

        if (currentGun == null || currentGun.isOther() || currentGun.isKnife() || currentGun.isGrenade()) return false;

        long cooldown = currentGun.isAutomatic() ? AUTO_COOLDOWN_MS : SEMI_COOLDOWN_MS;
        return lastShootPress == -1 || System.currentTimeMillis() - lastShootPress >= cooldown;
    }
}