package com.github.yuno779.philiatools.config;

import java.util.Locale;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * 世吞运维助手的标记呈现方式：线框模式与方块模式。
 *
 * <p>作为独立的枚举供 MaLiLib 的 {@code ConfigOptionList} 使用，按名称序列化 / 反序列化，
 * 在设置界面里渲染成普通的下拉选项行。两种模式共用同一套命中筛选逻辑，只改变绘制表现。
 */
public enum WorldAssistMode implements IConfigOptionListEntry
{
    /** 线框模式：给命中方块画完整 12 边穿墙线框。 */
    WIREFRAME ("Wireframe"),

    /** 方块模式：给命中方块画较宽的绿框，并在其顶部约 7 格处显示一个小方块。 */
    BLOCK     ("Block");

    private static final WorldAssistMode[] VALUES = values();

    private final String name;

    WorldAssistMode(String name)
    {
        this.name = name;
    }

    public boolean isWireframe()
    {
        return this == WIREFRAME;
    }

    public boolean isBlock()
    {
        return this == BLOCK;
    }

    @Override
    public String getStringValue()
    {
        return this.name;
    }

    @Override
    public String getDisplayName()
    {
        return StringUtils.translate("philiatools.config.value.worldAssistMode." +
                                     this.name.toLowerCase(Locale.ROOT));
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
        for (WorldAssistMode mode : VALUES)
        {
            if (mode.name.equalsIgnoreCase(value))
            {
                return mode;
            }
        }

        return WIREFRAME;
    }

    @Override
    public String toString()
    {
        return this.name;
    }
}
