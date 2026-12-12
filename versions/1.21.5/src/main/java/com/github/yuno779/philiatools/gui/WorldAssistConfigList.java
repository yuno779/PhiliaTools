package com.github.yuno779.philiatools.gui;

import com.github.yuno779.philiatools.config.Configs;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase.ConfigOptionWrapper;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;

/**
 * Config list that swaps in {@link WidgetWorldAssistRange} for the range row,
 * so that row gets an inline "同步投影选区" button right after its text field.
 * Every other row uses MaLiLib's standard widget.
 */
public class WorldAssistConfigList extends WidgetListConfigOptions
{
    public WorldAssistConfigList(int x, int y, int width, int height, int configWidth,
                                 float scrollbarScale, boolean showSearchField, GuiConfigsBase parent)
    {
        super(x, y, width, height, configWidth, scrollbarScale, showSearchField, parent);
    }

    @Override
    protected WidgetConfigOption createListEntryWidget(int x, int y, int listIndex,
                                                       boolean isOdd, ConfigOptionWrapper entry)
    {
        if (entry.getType() == ConfigOptionWrapper.Type.CONFIG
                && entry.getConfig() == Configs.Features.WORLD_ASSIST_RANGE)
        {
            return new WidgetWorldAssistRange(x, y, this.browserEntryWidth,
                    this.browserEntryHeight, this.maxLabelWidth, this.configWidth,
                    entry, listIndex, this.parent, this);
        }

        if (entry.getType() == ConfigOptionWrapper.Type.CONFIG
                && entry.getConfig() == Configs.Features.WORLD_ASSIST_BLOCKS)
        {
            return new WidgetWorldAssistBlocksRow(x, y, this.browserEntryWidth,
                    this.browserEntryHeight, this.maxLabelWidth, this.configWidth,
                    entry, listIndex, this.parent, this);
        }

        return super.createListEntryWidget(x, y, listIndex, isOdd, entry);
    }
}
