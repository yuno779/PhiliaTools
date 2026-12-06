package com.github.yuno779.philiatools.config;

import java.util.Locale;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * Filter for the "show enabled features" overlay: show every enabled boolean
 * option, or only those whose current value differs from the mod default.
 */
public enum EnabledFeaturesFilter implements IConfigOptionListEntry
{
    ALL         ("ALL"),
    NON_DEFAULT ("NON_DEFAULT");

    private static final EnabledFeaturesFilter[] VALUES = values();

    private final String name;

    EnabledFeaturesFilter(String name)
    {
        this.name = name;
    }

    public boolean isNonDefaultOnly()
    {
        return this == NON_DEFAULT;
    }

    @Override
    public String getStringValue()
    {
        return this.name;
    }

    @Override
    public String getDisplayName()
    {
        return StringUtils.translate("philiatools.config.value.enabledFeaturesFilter." + this.name.toLowerCase(Locale.ROOT));
    }

    @Override
    public IConfigOptionListEntry cycle(boolean forward)
    {
        int index = this.ordinal();
        index = forward ? (index + 1) % VALUES.length : (index - 1 + VALUES.length) % VALUES.length;
        return VALUES[index];
    }

    @Override
    public IConfigOptionListEntry fromString(String value)
    {
        for (EnabledFeaturesFilter filter : VALUES)
        {
            if (filter.name.equalsIgnoreCase(value))
            {
                return filter;
            }
        }

        return ALL;
    }

    @Override
    public String toString()
    {
        return this.name;
    }
}
