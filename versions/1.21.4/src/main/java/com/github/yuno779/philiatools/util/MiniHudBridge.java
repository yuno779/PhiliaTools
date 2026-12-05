package com.github.yuno779.philiatools.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import fi.dy.masa.malilib.util.data.tag.CompoundData;
import fi.dy.masa.malilib.util.data.tag.ListData;

/**
 * Runtime bridge to MiniHUD, used by the "minihud结构种子设定" feature only.
 *
 * <p>MiniHUD's own classes are only referenced reflectively on purpose:
 * PhiliaTools must still load and work when MiniHUD is not installed, and
 * compiling against MiniHUD's obfuscated class names would break on every
 * Minecraft version. All calls are best-effort and silently no-op when the
 * expected MiniHUD API is missing.
 */
public final class MiniHudBridge
{
    private static final String HUD_DATA_MANAGER = "fi.dy.masa.minihud.data.HudDataManager";
    private static final String DATA_STORAGE = "fi.dy.masa.minihud.util.DataStorage";
    private static final String RENDERER_TOGGLE = "fi.dy.masa.minihud.config.RendererToggle";

    /** Last generated structures (real id + all piece boxes), for periodic re-feed. */
    private static volatile List<LocalStructureGenerator.GeneratedStructure> cachedStructures;

    // Cached reflective access to MiniHUD's structure rendering master toggle.
    // Resolved once; the class name is looked up so this mod still loads fine
    // when MiniHUD is not installed.
    private static boolean structureToggleResolved = false;
    private static boolean structureToggleAvailable = false;
    private static Field structureToggleField = null;
    private static Method structureGetter = null;


    private MiniHudBridge()
    {
    }

    public static boolean isMiniHudLoaded()
    {
        try
        {
            Class.forName(HUD_DATA_MANAGER);
            return true;
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    /**
     * Detect a REAL ServUX connection on the STRUCTURE channel specifically.
     *
     * <p>This uses DataStorage.hasServuxServer(), which MiniHUD only sets to
     * true after a successful structure-channel handshake with a MATCHING
     * protocol version. That is exactly the case where the server's own ServUX
     * structure data must win and PhiliaTools must get out of the way.
     *
     * <p>A server that merely has ServUX but speaks the wrong structure
     * protocol leaves this false, so local seed-based generation keeps working
     * there.
     */
    public static boolean hasRealServux()
    {
        try
        {
            Class<?> storage = Class.forName(DATA_STORAGE);
            Object instance = storage.getMethod("getInstance").invoke(null);
            Method method = storage.getMethod("hasServuxServer");
            return Boolean.TRUE.equals(method.invoke(instance));
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    /**
     * READ-ONLY check of MiniHUD's structure rendering master toggle
     * (OVERLAY_STRUCTURE_MAIN_TOGGLE). This never modifies the toggle.
     *
     * <p>Used to skip the entire local generation pipeline while the user has
     * structure rendering switched off in MiniHUD - no boxes are drawn then,
     * so generating and feeding them would be pure wasted CPU. The moment the
     * user switches it on, generation resumes automatically. If MiniHUD is not
     * installed or the API changed, this returns {@code false} (do nothing).
     */
    public static boolean isStructureRenderingEnabled()
    {
        if (!structureToggleResolved)
        {
            try
            {
                Class<?> cls = Class.forName(RENDERER_TOGGLE);
                structureToggleField = cls.getField("OVERLAY_STRUCTURE_MAIN_TOGGLE");
                structureGetter = cls.getMethod("getBooleanValue");
                structureToggleAvailable = true;
            }
            catch (Throwable t)
            {
                structureToggleAvailable = false;
            }
            structureToggleResolved = true;
        }

        if (!structureToggleAvailable)
        {
            return false;
        }

        try
        {
            Object toggle = structureToggleField.get(null);
            return Boolean.TRUE.equals(structureGetter.invoke(toggle));
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    /** Push the configured seed into MiniHUD (same as its /minihud-seed command). */
    public static void setWorldSeed(long seed)
    {
        try
        {
            Class<?> cls = Class.forName(HUD_DATA_MANAGER);
            Object instance = cls.getMethod("getInstance").invoke(null);
            Method setSeed = cls.getMethod("setWorldSeed", long.class);
            setSeed.invoke(instance, seed);
        }
        catch (Throwable t)
        {
            // MiniHUD not installed or API changed - ignore
        }
    }

    /**
     * NOTE: PhiliaTools deliberately does NOT manipulate any MiniHUD toggle
     * or fake a ServUX connection. MiniHUD renders structures purely from its
     * own OVERLAY_STRUCTURE_MAIN_TOGGLE and per-type toggles, which stay 100%
     * under the user's control. We only feed structure NBT data; if the user
     * turns a toggle off, no boxes are drawn - exactly like vanilla MiniHUD.
     */

    /** Re-feed the last generated structures before MiniHUD expires them. */
    public static void refreshStructures()
    {
        List<LocalStructureGenerator.GeneratedStructure> cached = cachedStructures;
        if (cached != null && !cached.isEmpty())
        {
            feedStructures(cached);
        }
    }

    /**
     * Feed REAL generated structures into MiniHUD using its ServUX-style NBT
     * entry point. Each structure carries its real registry id (so MiniHUD
     * applies the correct per-type colour and the user's own type toggles) and
     * ALL of its piece bounding boxes (so the full structure shape is drawn).
     */
    public static void addStructures(List<LocalStructureGenerator.GeneratedStructure> structures)
    {
        if (structures == null || structures.isEmpty())
        {
            return;
        }
        cachedStructures = structures;
        feedStructures(structures);
    }

    private static void feedStructures(List<LocalStructureGenerator.GeneratedStructure> structures)
    {
        try
        {
            Class<?> storage = Class.forName(DATA_STORAGE);
            Object instance = storage.getMethod("getInstance").invoke(null);
            Method add = storage.getMethod("addOrUpdateStructuresFromServer", ListData.class, boolean.class);

            ListData entries = new ListData();
            for (LocalStructureGenerator.GeneratedStructure structure : structures)
            {
                ListData children = new ListData();
                for (int[] bb : structure.pieceBoxes)
                {
                    CompoundData component = new CompoundData();
                    component.putIntArray("BB", bb);
                    children.add(component);
                }

                CompoundData entry = new CompoundData();
                entry.putString("id", mapToMiniHudId(structure.id));
                entry.put("Children", children);
                entries.add(entry);
            }

            add.invoke(instance, entries, true);
        }
        catch (Throwable ignored)
        {
            // MiniHUD not installed or API changed - silently no-op
        }
    }

    /**
     * Map modern vanilla structure ids to the legacy ids MiniHUD's internal
     * StructureType lookup table understands. MiniHUD was built around old
     * names; feeding it 1.21 ids makes them fall through to UNKNOWN, which is
     * disabled by default and thus renders nothing. This is a plain id alias
     * table (MiniHUD's own), NOT a guess based on box size.
     */
    private static String mapToMiniHudId(String id)
    {
        if (id == null)
        {
            return "unknown";
        }

        return switch (id)
        {
            case "minecraft:ocean_monument"       -> "minecraft:monument";
            case "minecraft:nether_fortress"      -> "minecraft:fortress";
            case "minecraft:jungle_temple"        -> "minecraft:jungle_pyramid";
            case "minecraft:woodland_mansion"     -> "minecraft:mansion";
            default                               -> id;
        };
    }

    /** Forget cached structures (used when leaving a world). */
    public static void clearStructures()
    {
        cachedStructures = null;
    }

    /**
     * Remove the structure data that PhiliaTools previously injected, so the
     * server's own ServUX data can take over without any leftover local boxes.
     * Called once on the edge where a matching ServUX server is detected.
     */
    public static void clearInjectedStructures()
    {
        cachedStructures = null;
        try
        {
            Class<?> storage = Class.forName(DATA_STORAGE);
            Object instance = storage.getMethod("getInstance").invoke(null);
            Field mapField = storage.getDeclaredField("structures");
            mapField.setAccessible(true);
            Object map = mapField.get(instance);
            if (map instanceof java.util.Map<?, ?> multimap)
            {
                multimap.clear();
            }
        }
        catch (Throwable ignored)
        {
            // MiniHUD not installed or API changed - silently no-op
        }
    }

    private static Field findField(Class<?> cls, String name)
    {
        Class<?> current = cls;
        while (current != null)
        {
            try
            {
                return current.getDeclaredField(name);
            }
            catch (NoSuchFieldException ignored)
            {
                current = current.getSuperclass();
            }
        }
        return null;
    }

}
