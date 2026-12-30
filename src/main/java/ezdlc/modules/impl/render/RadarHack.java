package ezdlc.modules.impl.render;

import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RadarHack extends ModuleStructure {

    public static RadarHack getInstance() {
        return Instance.get(RadarHack.class);
    }

    public SliderSettings size = new SliderSettings("Size", "Radar widget size")
            .range(70.0f, 200.0f)
            .setValue(110.0f);

    public SliderSettings range = new SliderSettings("Range", "Radar detection range")
            .range(15.0f, 150.0f)
            .setValue(60.0f);

    public BooleanSetting rotate = new BooleanSetting("Rotate", "Rotate radar with camera yaw")
            .setValue(true);

    public BooleanSetting showViewCone = new BooleanSetting("View Cone", "Show player view direction")
            .setValue(true);

    public BooleanSetting showEnemies = new BooleanSetting("Enemies", "Show enemies on radar")
            .setValue(true);

    public BooleanSetting showTeammates = new BooleanSetting("Teammates", "Show teammates on radar")
            .setValue(true);

    public BooleanSetting showBomb = new BooleanSetting("Bomb", "Show C4 bomb on radar")
            .setValue(true);

    public ColorSetting enemyColor = new ColorSetting("Enemy Color", "Color for enemy dots")
            .value(0xFFFF4D4D)
            .visible(() -> showEnemies.isValue());

    public ColorSetting teammateColor = new ColorSetting("Teammate Color", "Color for teammate dots")
            .value(0xFF4DFF88)
            .visible(() -> showTeammates.isValue());

    public ColorSetting bombColor = new ColorSetting("Bomb Color", "Color for bomb icon")
            .value(0xFFFFAA33)
            .visible(() -> showBomb.isValue());

    public ColorSetting selfColor = new ColorSetting("Self Color", "Color for local player dot")
            .value(0xFFFFFFFF);

    public RadarHack() {
        super("RadarHack", "Displays a draggable 2D radar", ModuleCategory.RENDER);
        settings(
                new SeparatorSetting("Main"),
                size, range, rotate, showViewCone,
                new SeparatorSetting("Targets"),
                showEnemies, showTeammates, showBomb,
                new SeparatorSetting("Colors"),
                enemyColor, teammateColor, bombColor, selfColor
        );
    }
}
