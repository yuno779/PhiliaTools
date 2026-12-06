package com.github.yuno779.philiatools.util;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;

/**
 * Collects the mods listed in MaLiLib's config-screen mod switcher, together
 * with their authors, for the title-screen overlay.
 *
 * The list comes straight from MaLiLib's own registry of config handlers
 * (ConfigManager.modIdSet()) - the exact source of the drop-down the user sees
 * in-game. No prefix/author/dependency guessing: whatever MaLiLib registered
 * is shown. If MaLiLib is absent or its API changed, every loaded mod is shown
 * as a fallback so the list is never silently short.
 */
public final class MasaModListCollector
{
    public record ModEntry(String name, String authors)
    {
    }

    private MasaModListCollector()
    {
    }

    public static List<ModEntry> collect()
    {
        Set<String> modIds = registeredConfigModIds();
        List<ModEntry> result = new ArrayList<>();

        if (modIds != null && !modIds.isEmpty())
        {
            for (String id : modIds)
            {
                Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(id);
                if (container.isEmpty())
                {
                    continue;
                }
                addEntry(result, container.get().getMetadata());
            }
        }
        else
        {
            // No MaLiLib registry available - show all loaded mods.
            for (ModContainer container : FabricLoader.getInstance().getAllMods())
            {
                addEntry(result, container.getMetadata());
            }
        }

        result.sort(Comparator.comparing(e -> e.name().toLowerCase(Locale.ROOT)));
        return result;
    }

    /** Reads MaLiLib's config-handler registry through reflection for soft compat. */
    private static Set<String> registeredConfigModIds()
    {
        try
        {
            Class<?> managerClass = Class.forName("fi.dy.masa.malilib.config.ConfigManager",
                    false, MasaModListCollector.class.getClassLoader());
            Method getInstance = managerClass.getMethod("getInstance");
            Object manager = getInstance.invoke(null);
            Method modIdSet = managerClass.getMethod("modIdSet");
            Object value = modIdSet.invoke(manager);
            if (value instanceof Set<?> set)
            {
                Set<String> ids = new LinkedHashSet<>();
                for (Object item : set)
                {
                    if (item instanceof String s)
                    {
                        ids.add(s);
                    }
                }
                return ids;
            }
        }
        catch (Exception ignored)
        {
            // Fall through to "all mods".
        }
        return null;
    }

    private static void addEntry(List<ModEntry> result, ModMetadata meta)
    {
        String name = meta.getName();
        if (name == null || name.isEmpty())
        {
            name = meta.getId();
        }
        String authors = joinAuthors(meta.getAuthors());

        // One jar can provide multiple containers sharing the same display name
        // and authors (e.g. the printer wrapper and its nested core jar).
        ModEntry entry = new ModEntry(name, authors);
        if (!result.contains(entry))
        {
            result.add(entry);
        }
    }

    private static String joinAuthors(Iterable<Person> authors)
    {
        StringBuilder sb = new StringBuilder();
        for (Person person : authors)
        {
            if (sb.length() > 0)
            {
                sb.append(", ");
            }
            sb.append(person.getName());
        }
        return sb.toString();
    }
}
