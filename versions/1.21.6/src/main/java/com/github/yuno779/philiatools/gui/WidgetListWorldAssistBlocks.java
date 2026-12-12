package com.github.yuno779.philiatools.gui;

import java.util.Collection;

import com.github.yuno779.philiatools.config.Configs;

import fi.dy.masa.malilib.gui.widgets.WidgetListBase;
import fi.dy.masa.malilib.gui.widgets.WidgetListEntryBase;
import net.minecraft.world.level.block.state.BlockState;

/** List widget backed directly by the persisted block-state config. */
public class WidgetListWorldAssistBlocks
        extends WidgetListBase<BlockState, WidgetWorldAssistBlockEntry>
{
    public WidgetListWorldAssistBlocks(int x, int y, int width, int height)
    {
        super(x, y, width, height, null);
    }

    @Override
    protected Collection<BlockState> getAllEntries()
    {
        return Configs.Features.WORLD_ASSIST_BLOCKS.getBlockStates();
    }

    @Override
    protected WidgetWorldAssistBlockEntry createListEntryWidget(int x, int y, int listIndex,
                                                                boolean isOdd, BlockState entry)
    {
        return new WidgetWorldAssistBlockEntry(x, y, this.browserEntryWidth, listIndex, entry, this);
    }
}
