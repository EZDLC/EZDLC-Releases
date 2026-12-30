package ezdlc.modules.impl.player;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.PlayerCollisionEvent;
import ezdlc.events.impl.PushEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.MultiSelectSetting;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;

public class NoPush extends ModuleStructure {
    MultiSelectSetting ignoreSetting = new MultiSelectSetting("Ignore", "Types of pushes to ignore")
            .value("Water", "Blocks", "Collision", "Powder Snow", "Berries")
            .selected("Collision");

    public NoPush() {
        super("NoPush", "Prevents players from being pushed", ModuleCategory.PLAYER);
        settings(ignoreSetting);
        setWorkOnSafeMod(false);
    }

    @EventHandler
    public void onPush(PushEvent e) {
        switch (e.getType()) {
            case PushEvent.Type.COLLISION -> e.setCancelled(ignoreSetting.isSelected("Collision"));
            case PushEvent.Type.WATER -> e.setCancelled(ignoreSetting.isSelected("Water"));
            case PushEvent.Type.BLOCK -> e.setCancelled(ignoreSetting.isSelected("Blocks"));
        }
    }

    @EventHandler
    public void onPlayerCollision(PlayerCollisionEvent e) {
        Block block = e.getBlock();
        if (block.equals(Blocks.POWDER_SNOW)) e.setCancelled(ignoreSetting.isSelected("Powder Snow"));
        else if (block.equals(Blocks.SWEET_BERRY_BUSH)) e.setCancelled(ignoreSetting.isSelected("Berries"));
    }
}