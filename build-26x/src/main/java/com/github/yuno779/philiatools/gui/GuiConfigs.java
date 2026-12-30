package com.github.yuno779.philiatools.gui;

import java.util.ArrayList;
import java.util.List;

import com.github.yuno779.philiatools.Reference;
import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.config.Hotkeys;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import fi.dy.masa.malilib.gui.interfaces.IConfigGuiAllTab;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * Masa 系通用配置页面：全部 / 通用 / 功能 / 禁用 / 热键 五个分页。
 * 全部：所有配置项；通用：MiniHUD 种子；功能：普通功能开关；禁用：功能名标注为
 * 「禁用 XX」的开关；热键：动作热键。禁用栏放在功能与热键之间。
 * 与 Tweakeroo 等 Masa 系 Mod 保持相同的构造参数、分页按钮和翻译键规范，
 * 以免 PhiliaUI 接管布局后出现条目错位。
 */
public class GuiConfigs extends GuiConfigsBase implements IConfigGuiAllTab
{
    private static ConfigGuiTab tab = ConfigGuiTab.ALL;

    public GuiConfigs()
    {
        super(10, 50, Reference.MOD_ID, null, "philiatools.gui.title.configs", Reference.MOD_VERSION);
    }

    @Override
    public void initGui()
    {
        super.initGui();
        this.clearOptions();

        int x = 10;
        int y = 26;

        for (ConfigGuiTab tab : ConfigGuiTab.values())
        {
            if (!this.useAllTab() && tab == ConfigGuiTab.ALL)
            {
                continue;
            }

            x += this.createButton(x, y, -1, tab);
        }
    }

    private int createButton(int x, int y, int width, ConfigGuiTab tab)
    {
        ButtonGeneric button = new ButtonGeneric(x, y, width, 20, tab.getDisplayName());
        button.setEnabled(GuiConfigs.tab != tab);
        this.addButton(button, new ButtonListener(tab, this));

        return button.getWidth() + 2;
    }

    @Override
    public List<ConfigOptionWrapper> getConfigs()
    {
        if (tab == ConfigGuiTab.ALL)
        {
            return this.getAllConfigs();
        }
        else if (tab == ConfigGuiTab.GENERAL)
        {
            // LPCTools GUI position/size sliders come first, then the
            // quick-shulker parameters and the MiniHUD seed.
            return ConfigOptionWrapper.createFor(List.<IConfigBase>of(
                    Configs.Features.LPC_GUI_X,
                    Configs.Features.LPC_GUI_Y,
                    Configs.Features.LPC_GUI_SCALE,
                    Configs.Features.LPC_QUICK_SHULKER_COOLDOWN,
                    Configs.Features.LPC_QUICK_SHULKER_TIMEOUT,
                    Configs.Features.LPC_QUICK_SHULKER_AUTO_CLOSE,
                    Configs.Features.LPC_QUICK_SHULKER_DURABLE_GUARD,
                    Configs.Features.LPC_QUICK_SHULKER_DURABLE_THRESHOLD,
                    Configs.Features.LPC_QUICK_SHULKER_NO_DURABLE_IN_BOX,
                    Configs.Features.MINIHUD_SEED,
                    Configs.Features.QUICK_MINE_MODE,
                    Configs.Features.QUICK_MINE_MULTIPLIER,
                    Configs.Features.SHOW_ENABLED_FEATURES_FILTER,
                    Configs.Features.SHOW_PLAYER_POSITIONS_EDGE_DISTANCE,
                    Configs.Features.WORLD_ASSIST_MODE,
                    Configs.Features.WORLD_ASSIST_BLOCKS,
                    Configs.Features.WORLD_ASSIST_FLUIDS,
                    Configs.Features.WORLD_ASSIST_RANGE,
                    Configs.Features.WORLD_ASSIST_TRENCH,
                    Configs.Features.WORLD_ASSIST_COLOR,
                    Configs.Features.WORLD_ASSIST_LINE_WIDTH,
                    Configs.Features.WORLD_ASSIST_FALLING_HEIGHT));
        }
        else if (tab == ConfigGuiTab.FEATURES)
        {
            // 一般功能开关（Tweakeroo 式的开关 + 热键编辑行）。
            return ConfigOptionWrapper.createFor(Configs.Features.FEATURE_OPTIONS);
        }
        else if (tab == ConfigGuiTab.DISABLES)
        {
            // 禁用类功能：功能名标注为「禁用 XX」的开关，单独归到禁用栏。
            return ConfigOptionWrapper.createFor(Configs.Features.DISABLE_OPTIONS);
        }
        else if (tab == ConfigGuiTab.HOTKEYS)
        {
            return ConfigOptionWrapper.createFor(Hotkeys.HOTKEY_LIST);
        }

        return this.getAllConfigs();
    }

    @Override
    public boolean useAllTab()
    {
        return true;
    }

    @Override
    public List<ConfigOptionWrapper> getAllConfigs()
    {
        return ConfigOptionWrapper.createFor(Configs.OPTIONS);
    }

    @Override
    protected int getConfigWidth()
    {
        return tab == ConfigGuiTab.HOTKEYS ? 230 : 260;
    }

    @Override
    protected boolean useKeybindSearch()
    {
        return true;
    }

    @Override
    protected WidgetListConfigOptions createListWidget(int x, int y)
    {
        return new WorldAssistConfigList(x, y, this.getBrowserWidth(), this.getBrowserHeight(),
                this.getConfigWidth(), 0F, this.useKeybindSearch(), this);
    }

    private record ButtonListener(ConfigGuiTab tab, GuiConfigs parent) implements IButtonActionListener
    {
        @Override
        public void actionPerformedWithButton(ButtonBase button, int mouseButton)
        {
            GuiConfigs.tab = this.tab;
            this.parent.reCreateListWidget(); // 应用新的配置列宽
            if (this.parent.getListWidget() != null)
            {
                this.parent.getListWidget().resetScrollbarPosition();
            }
            this.parent.initGui();
        }
    }

    public enum ConfigGuiTab
    {
        ALL      (IConfigGuiAllTab.getTranslationKey()),
        GENERAL  ("philiatools.gui.button.config_gui.general"),
        FEATURES ("philiatools.gui.button.config_gui.features"),
        DISABLES ("philiatools.gui.button.config_gui.disables"),
        HOTKEYS  ("philiatools.gui.button.config_gui.hotkeys");

        private final String translationKey;

        ConfigGuiTab(String translationKey)
        {
            this.translationKey = translationKey;
        }

        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }
    }
}
