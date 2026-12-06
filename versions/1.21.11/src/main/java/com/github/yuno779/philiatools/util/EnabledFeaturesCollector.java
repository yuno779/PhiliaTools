package com.github.yuno779.philiatools.util;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.config.EnabledFeaturesFilter;

import fi.dy.masa.malilib.config.IConfigBoolean;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Collects every enabled boolean toggle from the installed masa-suite mods.
 *
 * Pure reflection with soft dependencies: a mod that is not installed (or
 * whose class layout changed) is simply skipped. Nothing is linked at
 * compile time except MaLiLib's IConfigBoolean interface.
 *
 * Only boolean on/off options are collected - option lists, integers,
 * strings and other non-boolean config types are ignored, as requested.
 */
public final class EnabledFeaturesCollector
{
    /** One mod's scan plan: mod id + config/toggle classes to reflect. */
    private record ModPlan(String modId, String displayName, String[] classes)
    {
    }

    private static final ModPlan[] PLANS = new ModPlan[] {
            new ModPlan("tweakeroo", "Tweakeroo", new String[] {
                    "fi.dy.masa.tweakeroo.config.Configs",
                    "fi.dy.masa.tweakeroo.config.Configs$Generic",
                    "fi.dy.masa.tweakeroo.config.Configs$Disable",
                    "fi.dy.masa.tweakeroo.config.Configs$Fixes",
                    "fi.dy.masa.tweakeroo.config.Configs$Lists",
                    "fi.dy.masa.tweakeroo.config.Configs$Internal",
                    "fi.dy.masa.tweakeroo.config.FeatureToggle" }),
            new ModPlan("litematica", "Litematica", new String[] {
                    "fi.dy.masa.litematica.config.Configs",
                    "fi.dy.masa.litematica.config.Configs$Generic",
                    "fi.dy.masa.litematica.config.Configs$Visuals",
                    "fi.dy.masa.litematica.config.Configs$InfoOverlays",
                    "fi.dy.masa.litematica.config.Configs$Colors" }),
            new ModPlan("minihud", "MiniHUD", new String[] {
                    "fi.dy.masa.minihud.config.Configs",
                    "fi.dy.masa.minihud.config.Configs$Generic",
                    "fi.dy.masa.minihud.config.Configs$Colors",
                    "fi.dy.masa.minihud.config.InfoToggle",
                    "fi.dy.masa.minihud.config.RendererToggle",
                    "fi.dy.masa.minihud.config.StructureToggle" }),
            new ModPlan("itemscroller", "ItemScroller", new String[] {
                    "fi.dy.masa.itemscroller.config.Configs",
                    "fi.dy.masa.itemscroller.config.Configs$Generic",
                    "fi.dy.masa.itemscroller.config.Configs$Toggles" })
    };

    /** One collected enabled toggle, ready to render. */
    public record Entry(String modName, String name)
    {
    }

    private EnabledFeaturesCollector()
    {
    }

    /**
     * Rebuild the enabled-feature list. Called from the render hook at a
     * throttled interval, so a modest amount of reflection is acceptable.
     */
    public static List<Entry> collect()
    {
        boolean nonDefaultOnly = ((EnabledFeaturesFilter) Configs.Features.SHOW_ENABLED_FEATURES_FILTER
                .getOptionListValue()).isNonDefaultOnly();

        List<Entry> result = new ArrayList<>();
        for (ModPlan plan : PLANS)
        {
            if (!FabricLoader.getInstance().isModLoaded(plan.modId()))
            {
                continue;
            }

            // De-duplicate by config object identity (a toggle can be exposed
            // through more than one class/enum).
            Set<IConfigBoolean> seen = new LinkedHashSet<>();
            List<String> names = new ArrayList<>();

            for (String className : plan.classes())
            {
                try
                {
                    Class<?> clazz = Class.forName(className, false, EnabledFeaturesCollector.class.getClassLoader());
                    scanClass(clazz, seen, names, nonDefaultOnly);
                }
                catch (ClassNotFoundException | LinkageError ignored)
                {
                    // Version difference: this class simply does not exist here.
                }
                catch (Exception ignored)
                {
                    // Never let a reflection failure break the renderer.
                }
            }

            for (String name : names)
            {
                result.add(new Entry(plan.displayName(), name));
            }
        }

        return result;
    }

    private static void scanClass(Class<?> clazz, Set<IConfigBoolean> seen,
                                  List<String> names, boolean nonDefaultOnly)
    {
        // Static fields on Configs holder classes (ConfigBoolean / ConfigBooleanHotkeyed).
        for (Field field : clazz.getDeclaredFields())
        {
            if (!Modifier.isStatic(field.getModifiers()))
            {
                continue;
            }

            Object value;
            try
            {
                field.setAccessible(true);
                value = field.get(null);
            }
            catch (Exception ignored)
            {
                continue;
            }

            if (value instanceof IConfigBoolean toggle)
            {
                addIfEnabled(toggle, seen, names, nonDefaultOnly);
            }
        }

        // Enum toggles such as FeatureToggle / InfoToggle / RendererToggle.
        if (clazz.isEnum())
        {
            Object[] constants = clazz.getEnumConstants();
            if (constants != null)
            {
                for (Object constant : constants)
                {
                    if (constant instanceof IConfigBoolean toggle)
                    {
                        addIfEnabled(toggle, seen, names, nonDefaultOnly);
                    }
                }
            }
        }
    }

    private static void addIfEnabled(IConfigBoolean toggle, Set<IConfigBoolean> seen,
                                     List<String> names, boolean nonDefaultOnly)
    {
        if (!toggle.getBooleanValue())
        {
            return;
        }

        if (nonDefaultOnly && toggle.getBooleanValue() == toggle.getDefaultBooleanValue())
        {
            return;
        }

        if (!seen.add(toggle))
        {
            return;
        }

        String name = safeName(toggle);
        if (name != null && !name.isEmpty())
        {
            names.add(name);
        }
    }

    private static String safeName(IConfigBoolean toggle)
    {
        try
        {
            // getTranslatedName() pulls the mod's own language file, so the
            // zh_cn name shows up automatically without us shipping translations.
            String translated = toggle.getTranslatedName();
            if (translated != null && !translated.isEmpty())
            {
                return translated;
            }
        }
        catch (Exception ignored)
        {
        }

        try
        {
            if (toggle instanceof fi.dy.masa.malilib.config.IConfigBase base)
            {
                return base.getName();
            }
        }
        catch (Exception ignored)
        {
        }

        return null;
    }
}
