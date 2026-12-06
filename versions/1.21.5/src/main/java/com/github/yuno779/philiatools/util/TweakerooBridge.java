package com.github.yuno779.philiatools.util;

import java.lang.reflect.Method;

import com.github.yuno779.philiatools.PhiliaTools;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;

/**
 * Soft dependency on Tweakeroo's automatic effective-tool switching.
 *
 * Nothing is linked at compile time: when Tweakeroo is absent, has an
 * incompatible version, or its TWEAK_TOOL_SWITCH toggle is off, every method
 * is a no-op and fast mining still works with the currently held item.
 *
 * Reflection layout and the exact toggle/method names follow
 * Litematica-Printer-Hana (AGPL-3.0) ModUtils.
 */
public final class TweakerooBridge
{
    private static final Object TOOL_SWITCH_TOGGLE;
    private static final Method GET_BOOLEAN_VALUE;
    private static final Method TRY_SWITCH_TO_EFFECTIVE_TOOL;

    static
    {
        Object toggle = null;
        Method getBoolean = null;
        Method switchTool = null;

        if (FabricLoader.getInstance().isModLoaded("tweakeroo"))
        {
            try
            {
                Class<?> featureToggleClass = Class.forName("fi.dy.masa.tweakeroo.config.FeatureToggle");
                toggle = featureToggleClass.getField("TWEAK_TOOL_SWITCH").get(null);

                Class<?> configBooleanClass = Class.forName("fi.dy.masa.malilib.config.IConfigBoolean");
                getBoolean = configBooleanClass.getDeclaredMethod("getBooleanValue");

                Class<?> inventoryUtilsClass = Class.forName("fi.dy.masa.tweakeroo.util.InventoryUtils");
                switchTool = inventoryUtilsClass.getDeclaredMethod("trySwitchToEffectiveTool", BlockPos.class);
            }
            catch (Throwable t)
            {
                // Different Tweakeroo version or a renamed method: degrade to
                // plain fast mining without breaking the game.
                PhiliaTools.LOGGER.info("[PhiliaTools] Tweakeroo tool-switch hook unavailable: {}",
                        t.getClass().getSimpleName());
                toggle = null;
                getBoolean = null;
                switchTool = null;
            }
        }

        TOOL_SWITCH_TOGGLE = toggle;
        GET_BOOLEAN_VALUE = getBoolean;
        TRY_SWITCH_TO_EFFECTIVE_TOOL = switchTool;
    }

    private TweakerooBridge()
    {
    }

    /**
     * Call immediately before a fast-mining action so Tweakeroo can equip the
     * effective tool for that block. Safe to call every tick.
     */
    public static void switchToolFor(BlockPos pos)
    {
        if (pos == null || !isToolSwitchEnabled())
        {
            return;
        }

        try
        {
            TRY_SWITCH_TO_EFFECTIVE_TOOL.invoke(null, pos);
        }
        catch (Throwable t)
        {
            // Never spam the log for per-tick reflection failures.
            PhiliaTools.LOGGER.debug("[PhiliaTools] Tweakeroo trySwitchToEffectiveTool failed: {}",
                    t.toString());
        }
    }

    private static boolean isToolSwitchEnabled()
    {
        if (TOOL_SWITCH_TOGGLE == null || GET_BOOLEAN_VALUE == null || TRY_SWITCH_TO_EFFECTIVE_TOOL == null)
        {
            return false;
        }

        try
        {
            return (Boolean) GET_BOOLEAN_VALUE.invoke(TOOL_SWITCH_TOGGLE);
        }
        catch (Throwable t)
        {
            return false;
        }
    }
}
