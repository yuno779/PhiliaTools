package com.github.yuno779.philiatools.config;

import java.util.ArrayList;
import java.util.List;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import fi.dy.masa.malilib.config.ConfigType;
import fi.dy.masa.malilib.config.options.ConfigBase;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Compatibility implementation of MaLiLib's ConfigBlockStateList for MCP
 * versions whose MaLiLib does not ship that option type. It stores a list of
 * {@link BlockState}s and serialises each state through the vanilla
 * {@link BlockState#CODEC} so the persisted config keeps full state data
 * (block id and properties), not just the block name.
 *
 * <p>The dirty flag is tracked locally because older MaLiLib ConfigBase has
 * no markDirty()/isDirty() machinery.</p>
 */
public class ConfigBlockStateList extends ConfigBase<ConfigBlockStateList>
{
    private final ImmutableList<BlockState> defaultStates;
    private List<BlockState> states;
    private boolean modified;

    public ConfigBlockStateList(String name, ImmutableList<BlockState> defaultStates)
    {
        super(ConfigType.STRING_LIST, name);
        this.defaultStates = defaultStates;
        this.states = new ArrayList<>(defaultStates);
    }

    public List<BlockState> getBlockStates()
    {
        return this.states;
    }

    public ImmutableList<BlockState> getDefaultBlockStates()
    {
        return this.defaultStates;
    }

    public void setBlockStates(List<BlockState> states)
    {
        this.states = new ArrayList<>(states);
    }

    /** Marks the config modified and dirty. Call after editing the list. */
    public void setModified()
    {
        this.modified = true;
    }

    /** Alias used by the GUI code on newer MaLiLib versions. */
    public void markDirty()
    {
        this.modified = true;
    }

    @Override
    public boolean isModified()
    {
        return this.modified;
    }

    @Override
    public void resetToDefault()
    {
        this.states = new ArrayList<>(this.defaultStates);
        this.modified = false;
    }

    @Override
    public JsonElement getAsJsonElement()
    {
        JsonArray arr = new JsonArray();
        for (BlockState state : this.states)
        {
            JsonElement element = BlockState.CODEC.encodeStart(JsonOps.INSTANCE, state)
                    .result().orElse(null);
            if (element != null && !element.isJsonNull())
            {
                arr.add(element);
            }
        }
        return arr;
    }

    @Override
    public void setValueFromJsonElement(JsonElement element)
    {
        List<BlockState> parsed = new ArrayList<>();
        if (element != null && element.isJsonArray())
        {
            for (JsonElement entry : element.getAsJsonArray())
            {
                BlockState.CODEC.parse(JsonOps.INSTANCE, entry).result().ifPresent(parsed::add);
            }
        }
        this.states = parsed;
        this.modified = false;
    }
}
