package ezdlc.mixin;

import ezdlc.events.api.EventManager;
import ezdlc.events.impl.BossBarEvent;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.entity.boss.BossBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.*;

@Mixin(BossBarHud.class)
public class BossBarMixin {

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/Map;values()Ljava/util/Collection;"))
    private Collection<BossBar> getBossbars(Map<UUID, BossBar> bossBarMap) {
        Collection<BossBar> originalBossBars = bossBarMap.values();
        EventManager.callEvent(new BossBarEvent(originalBossBars));
        return originalBossBars;
    }

    @Inject(method = "renderBossBar(Lnet/minecraft/client/gui/DrawContext;IILnet/minecraft/entity/boss/BossBar;)V",
            at = @At("HEAD"))
    private void safetyFilterIndividualBossBar(DrawContext context, int x, int y, BossBar bossBar, CallbackInfo ci) {
        EventManager.callEvent(new BossBarEvent(Collections.singleton(bossBar)));
    }
}