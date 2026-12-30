package ezdlc.util.render.fakeplayer;

import ezdlc.IMinecraft;
import lombok.Getter;

@Getter
public class FakePlayerManager implements IMinecraft {
    private static FakePlayerManager instance;
    private FakePlayer fakePlayer;
    private boolean isActive = false;
    
    public static FakePlayerManager getInstance() {
        if (instance == null) instance = new FakePlayerManager();
        return instance;
    }
    
    public void spawnFakePlayer() {
        if (fakePlayer != null) {
            removeFakePlayer();
        }
        
        if (mc.player != null && mc.world != null) {
            fakePlayer = new FakePlayer(mc.world);
            isActive = true;
        }
    }
    
    public void removeFakePlayer() {
        if (fakePlayer != null) {
            fakePlayer.remove();
            fakePlayer = null;
        }
        isActive = false;
    }
    
    public void updateFakePlayer() {
        if (isActive && fakePlayer != null && mc.player != null) {
            fakePlayer.update();
        }
    }
}