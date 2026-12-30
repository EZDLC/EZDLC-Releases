package ezdlc.util.modules;

import ezdlc.modules.impl.misc.Settings;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import ezdlc.IMinecraft;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.KeyEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.setting.Setting;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.GroupSetting;
import ezdlc.modules.module.setting.implement.MultiSelectSetting;
import ezdlc.modules.module.setting.implement.RangeSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.List;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ModuleSwitcher implements IMinecraft {
    List<ModuleStructure> moduleStructures;

    public ModuleSwitcher(List<ModuleStructure> moduleStructures) {
        this.moduleStructures = moduleStructures;
        EventManager.register(this);
    }

    @EventHandler
    public void onKey(KeyEvent event) {
        if (mc.currentScreen != null) return;
        int eventType = event.type() == InputUtil.Type.MOUSE ? 0 : 1;
        for (ModuleStructure moduleStructure : moduleStructures) {
            if (event.key() == moduleStructure.getKey() && moduleStructure.getType() == eventType) {
                try {
                    handleModuleState(moduleStructure, event.action());
                } catch (Exception e) {
                }
            }
            if (!moduleStructure.isWorkOnSafeMod()
                    && Settings.getInstance() != null
                    && Settings.getInstance().getSafeMod().isValue()) {
                disableSettingsBinds(moduleStructure.settings());
                continue;
            }
            handleSettingsBinds(moduleStructure.settings(), event.key(), eventType, event.action());
        }
    }

    private void disableSettingsBinds(List<Setting> settings) {
        if (settings == null) return;
        for (Setting setting : settings) {
            if (setting instanceof SliderSettings sliderSetting) {
                sliderSetting.setBindActive(false);
            } else if (setting instanceof RangeSetting rangeSetting) {
                rangeSetting.setBindActive(false);
            } else if (setting instanceof SelectSetting selectSetting) {
                selectSetting.setBindActive(false);
            } else if (setting instanceof MultiSelectSetting multiSetting) {
                multiSetting.setBindActive(false);
            } else if (setting instanceof GroupSetting groupSetting) {
                disableSettingsBinds(groupSetting.getSubSettings());
            }
        }
    }

    private void handleSettingsBinds(List<Setting> settings, int key, int eventType, int action) {
        if (settings == null || key == GLFW.GLFW_KEY_UNKNOWN) return;
        for (Setting setting : settings) {
            if (setting instanceof BooleanSetting boolSetting) {
                if (boolSetting.getKey() == key && boolSetting.getType() == eventType) {
                    if (boolSetting.isHoldMode()) {
                        if (action == 1) boolSetting.setValue(true);
                        else if (action == 0) boolSetting.setValue(false);
                    } else if (action == 1) {
                        boolSetting.setValue(!boolSetting.isValue());
                    }
                }
            } else if (setting instanceof SliderSettings sliderSetting) {
                if (sliderSetting.getKey() == key && sliderSetting.getType() == eventType) {
                    if (sliderSetting.isHoldMode()) {
                        if (action == 1) sliderSetting.setBindActive(true);
                        else if (action == 0) sliderSetting.setBindActive(false);
                    } else if (action == 1) {
                        sliderSetting.setBindActive(!sliderSetting.isBindActive());
                    }
                }
            } else if (setting instanceof RangeSetting rangeSetting) {
                if (rangeSetting.getKey() == key && rangeSetting.getType() == eventType) {
                    if (rangeSetting.isHoldMode()) {
                        if (action == 1) rangeSetting.setBindActive(true);
                        else if (action == 0) rangeSetting.setBindActive(false);
                    } else if (action == 1) {
                        rangeSetting.setBindActive(!rangeSetting.isBindActive());
                    }
                }
            } else if (setting instanceof SelectSetting selectSetting) {
                if (selectSetting.getKey() == key && selectSetting.getType() == eventType) {
                    if (selectSetting.isHoldMode()) {
                        if (action == 1) selectSetting.setBindActive(true);
                        else if (action == 0) selectSetting.setBindActive(false);
                    } else if (action == 1) {
                        selectSetting.setBindActive(!selectSetting.isBindActive());
                    }
                }
            } else if (setting instanceof MultiSelectSetting multiSetting) {
                if (multiSetting.getKey() == key && multiSetting.getType() == eventType) {
                    if (multiSetting.isHoldMode()) {
                        if (action == 1) multiSetting.setBindActive(true);
                        else if (action == 0) multiSetting.setBindActive(false);
                    } else if (action == 1) {
                        multiSetting.setBindActive(!multiSetting.isBindActive());
                    }
                }
            } else if (setting instanceof GroupSetting groupSetting) {
                handleSettingsBinds(groupSetting.getSubSettings(), key, eventType, action);
            }
        }
    }

    private void handleModuleState(ModuleStructure moduleStructure, int action) {
        if (moduleStructure.isHoldMode()) {
            if (action == 1) {
                moduleStructure.setState(true);
            } else if (action == 0) {
                moduleStructure.setState(false);
            }
        } else {
            if (action == 1) {
                moduleStructure.switchState();
            }
        }
    }

//    private void handleException(String moduleName, Exception e) {
//        final ConsoleLogger consoleLogger = new ConsoleLogger();
//
//        if (e instanceof ModuleException) {
//            logDirect("[" + moduleName + "] " + Formatting.RED + e.getMessage());
//        } else {
//            consoleLogger.log("Error in module " + moduleName + ": " + e.getMessage());
//        }
//    }
}
