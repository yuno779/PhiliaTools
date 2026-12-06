package com.github.yuno779.philiatools.util;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.PackResources;

import com.github.yuno779.philiatools.PhiliaTools;

/**
 * Rebuilds a complete worldgen {@link RegistryAccess} on the multiplayer
 * client. The server only synchronises a small subset of registries; structure
 * placement needs structure_set / biome / noise_settings / noise / processor
 * lists, which are NOT synced. The vanilla definitions for all of them are in
 * the game jar under data/minecraft/worldgen/**, so we load them directly.
 */
public final class VanillaRegistryRebuilder
{
    private static volatile RegistryAccess.Frozen cached;
    private static volatile boolean attempted;

    private VanillaRegistryRebuilder()
    {
    }

    /** Returns a complete registry access, or null if it could not be built. */
    public static RegistryAccess.Frozen get()
    {
        if (attempted)
        {
            return cached;
        }

        synchronized (VanillaRegistryRebuilder.class)
        {
            if (attempted)
            {
                return cached;
            }
            attempted = true;

            try
            {
                List<String> jsonPaths = findVanillaDataFiles();

                if (jsonPaths.isEmpty())
                {
                    PhiliaTools.LOGGER.warn("[SeedFix] no vanilla data files found on classpath");
                    cached = null;
                    return null;
                }

                // A dummy PackResources is required by the Resource wrapper.
                // RegistryDataLoader only needs the InputStream, not pack metadata.
                PackResources dummy = new DummyPackResources();
                ClasspathDataResourceManager rm = new ClasspathDataResourceManager(dummy, jsonPaths);
                PhiliaTools.LOGGER.info("[SeedFix] loaded {} vanilla data files", rm.size());

                // worldgen codecs reference built-in registries AND their
                // tags (e.g. #minecraft:enchantable/*). Reproduce the vanilla
                // WorldLoader sequence: load the STATIC layer, load its tags
                // from the data pack, then build tag-aware lookups as context.
                RegistryAccess.Frozen staticLayer = RegistryLayer.createRegistryAccess()
                        .getLayer(RegistryLayer.STATIC);
                var pendingTags = net.minecraft.tags.TagLoader
                        .loadTagsForExistingRegistries(rm, staticLayer);
                List<HolderLookup.RegistryLookup<?>> context =
                        net.minecraft.tags.TagLoader.buildUpdatedLookups(staticLayer, pendingTags);
                //#if MC>=260300
                cached = RegistryDataLoader.load(rm, context, RegistryDataLoader.WORLD_REGISTRIES, Runnable::run).join();
                //#else
                //$$                cached = RegistryDataLoader.load(rm, context, RegistryDataLoader.WORLDGEN_REGISTRIES, Runnable::run).join();
                //#endif
                PhiliaTools.LOGGER.info("[SeedFix] rebuilt worldgen registries, structure_set present: {}",
                        cached.lookup(Registries.STRUCTURE_SET).isPresent());
            }
            catch (Throwable t)
            {
                PhiliaTools.LOGGER.warn("[SeedFix] registry rebuild failed: {}", t.toString());
                cached = null;
            }

            return cached;
        }
    }

    /** Retry on next call (e.g. after changing worlds). */
    public static void reset()
    {
        attempted = false;
        cached = null;
    }

    /** Find all data/**&#47;*.json resources via the game jar on the classpath. */
    private static List<String> findVanillaDataFiles()
    {
        List<String> paths = new ArrayList<>();
        final String probe = "data/minecraft/worldgen/structure_set/ocean_monuments.json";
        java.util.Set<String> seenJars = new java.util.HashSet<>();

        try
        {
            ClassLoader[] loaders = new ClassLoader[] {
                    Thread.currentThread().getContextClassLoader(),
                    VanillaRegistryRebuilder.class.getClassLoader(),
                    net.minecraft.client.Minecraft.class.getClassLoader()
            };
            for (ClassLoader cl : loaders)
            {
                if (cl == null)
                {
                    continue;
                }
                // Directory entries are usually absent from the game jar, so
                // locate it via a known concrete data file instead.
                Enumeration<URL> urls = cl.getResources(probe);
                while (urls.hasMoreElements())
                {
                    URL url = urls.nextElement();
                    if ("jar".equals(url.getProtocol()))
                    {
                        String spec = url.toExternalForm();
                        int bang = spec.indexOf('!');
                        if (bang < 0)
                        {
                            continue;
                        }
                        String jarPath = spec.substring(4, bang);
                        if (seenJars.add(jarPath))
                        {
                            collectFromJar(jarPath, paths);
                        }
                    }
                }
                if (!paths.isEmpty())
                {
                    break;
                }
            }
        }
        catch (Throwable t)
        {
            PhiliaTools.LOGGER.warn("[SeedFix] data file discovery failed: {}", t.toString());
        }

        // Last resort: derive the game jar from Minecraft's own code source.
        if (paths.isEmpty())
        {
            try
            {
                java.security.CodeSource cs = net.minecraft.client.Minecraft.class
                        .getProtectionDomain().getCodeSource();
                if (cs != null && cs.getLocation() != null)
                {
                    String jarPath = cs.getLocation().toExternalForm();
                    if (jarPath.startsWith("file:"))
                    {
                        collectFromJar(jarPath, paths);
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
        }

        return paths;
    }

    private static void collectFromJar(String jarPathRaw, List<String> out)
    {
        String jarPath = jarPathRaw;
        if (jarPath.startsWith("file:"))
        {
            jarPath = jarPath.substring("file:".length());
        }
        try (JarFile jar = new JarFile(java.net.URLDecoder.decode(jarPath, "UTF-8")))
        {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements())
            {
                JarEntry e = entries.nextElement();
                String name = e.getName();
                if (!e.isDirectory() && name.startsWith("data/") && name.endsWith(".json"))
                {
                    out.add(name);
                }
            }
        }
        catch (IOException | RuntimeException ignored)
        {
        }
    }
}
