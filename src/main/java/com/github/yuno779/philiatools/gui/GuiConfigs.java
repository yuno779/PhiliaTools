package com.github.yuno779.philiatools.gui;

import java.util.List;

import com.github.yuno779.philiatools.Reference;
import com.github.yuno779.philiatools.config.Configs;
import fi.dy.masa.malilib.gui.GuiConfigsBase;

public class GuiConfigs extends GuiConfigsBase
{
    public GuiConfigs()
    {
        super(10, 50, Reference.MOD_ID, null, "philiatools.gui.title.configs");
    }

    @Override
    public List<ConfigOptionWrapper> getConfigs()
    {
        return ConfigOptionWrapper.createFor(Configs.OPTIONS);
    }

    @Override
    protected int getConfigWidth()
    {
        return 330;
    }

    @Override
    protected boolean useKeybindSearch()
    {
        return true;
    }
}
