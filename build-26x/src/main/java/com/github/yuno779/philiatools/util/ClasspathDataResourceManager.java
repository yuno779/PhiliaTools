package com.github.yuno779.philiatools.util;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceProvider;

/**
 * A minimal {@link ResourceManager} that serves vanilla data-pack JSONs from
 * the game jar's classpath ({@code data/<namespace>/...}).
 *
 * <p>Multiplayer clients do not receive the worldgen registries (structure_set,
 * biome, noise_settings, ...) from the server, but the vanilla data files that
 * define them are shipped in the game jar. This manager exposes those files to
 * {@code RegistryDataLoader} so we can rebuild a complete RegistryAccess for
 * client-side structure generation - the same data a seed finder uses.
 */
public final class ClasspathDataResourceManager implements ResourceManager
{
    private final Map<Identifier, byte[]> data = new HashMap<>();
    private final Set<String> namespaces = new HashSet<>();
    private final PackResources dummyPack;

    public ClasspathDataResourceManager(PackResources dummyPack, List<String> jsonPaths)
    {
        this.dummyPack = dummyPack;
        for (String path : jsonPaths)
        {
            // path looks like "data/minecraft/worldgen/structure_set/ocean_monuments.json"
            String withoutPrefix = path.substring("data/".length());
            int firstSlash = withoutPrefix.indexOf('/');
            if (firstSlash < 0)
            {
                continue;
            }
            String namespace = withoutPrefix.substring(0, firstSlash);
            String rest = withoutPrefix.substring(firstSlash + 1); // e.g. worldgen/structure_set/xxx.json
            if (!rest.endsWith(".json"))
            {
                continue;
            }

            InputStream in = Thread.currentThread().getContextClassLoader()
                    .getResourceAsStream(path);
            if (in == null)
            {
                in = ClasspathDataResourceManager.class.getClassLoader().getResourceAsStream(path);
            }
            if (in == null)
            {
                continue;
            }

            try (InputStream stream = in)
            {
                this.data.put(Identifier.parse(namespace + ":" + rest), stream.readAllBytes());
                this.namespaces.add(namespace);
            }
            catch (IOException ignored)
            {
            }
        }
    }

    /** Number of data files actually loaded - useful for diagnostics. */
    public int size()
    {
        return this.data.size();
    }

    @Override
    public Set<String> getNamespaces()
    {
        return this.namespaces;
    }

    @Override
    public Optional<Resource> getResource(Identifier id)
    {
        List<Resource> stack = getResourceStack(id);
        return stack.isEmpty() ? Optional.empty() : Optional.of(stack.get(0));
    }

    @Override
    public List<Resource> getResourceStack(Identifier id)
    {
        byte[] bytes = this.data.get(id);
        if (bytes == null)
        {
            return List.of();
        }
        return List.of(new Resource(this.dummyPack, () -> new java.io.ByteArrayInputStream(bytes)));
    }

    /**
     * Match resources under a directory prefix. The prefix MUST be treated as
     * a whole directory: a plain startsWith would wrongly let
     * "worldgen/noise" also match "worldgen/noise_settings/*".
     */
    private static boolean underPath(String resourcePath, String prefix)
    {
        if (prefix.isEmpty() || prefix.equals("/"))
        {
            return true;
        }
        String normalized = prefix.endsWith("/") ? prefix : prefix + "/";
        return resourcePath.startsWith(normalized);
    }

    //#if MC>=260300
    @Override
    public Map<Identifier, Resource> listResources(String startingPath, ResourceManager.Selector filter)
    {
        Map<Identifier, Resource> result = new HashMap<>();
        for (Map.Entry<Identifier, byte[]> entry : this.data.entrySet())
        {
            Identifier id = entry.getKey();
            if (underPath(id.getPath(), startingPath) && filter.isIncluded(id))
            {
                byte[] bytes = entry.getValue();
                result.put(id, new Resource(this.dummyPack, () -> new java.io.ByteArrayInputStream(bytes)));
            }
        }
        return result;
    }

    @Override
    public Map<Identifier, List<Resource>> listResourceStacks(String startingPath, ResourceManager.Selector filter)
    {
        Map<Identifier, List<Resource>> result = new HashMap<>();
        for (Map.Entry<Identifier, byte[]> entry : this.data.entrySet())
        {
            Identifier id = entry.getKey();
            if (underPath(id.getPath(), startingPath) && filter.isIncluded(id))
            {
                byte[] bytes = entry.getValue();
                result.put(id, List.of(new Resource(this.dummyPack, () -> new java.io.ByteArrayInputStream(bytes))));
            }
        }
        return result;
    }
    //#else
    //$$    @Override
    //$$    public Map<Identifier, Resource> listResources(String startingPath, Predicate<Identifier> filter)
    //$$    {
    //$$        Map<Identifier, Resource> result = new HashMap<>();
    //$$        for (Map.Entry<Identifier, byte[]> entry : this.data.entrySet())
    //$$        {
    //$$            Identifier id = entry.getKey();
    //$$            if (underPath(id.getPath(), startingPath) && filter.test(id))
    //$$            {
    //$$                byte[] bytes = entry.getValue();
    //$$                result.put(id, new Resource(this.dummyPack, () -> new java.io.ByteArrayInputStream(bytes)));
    //$$            }
    //$$        }
    //$$        return result;
    //$$    }
    //$$
    //$$    @Override
    //$$    public Map<Identifier, List<Resource>> listResourceStacks(String startingPath, Predicate<Identifier> filter)
    //$$    {
    //$$        Map<Identifier, List<Resource>> result = new HashMap<>();
    //$$        for (Map.Entry<Identifier, byte[]> entry : this.data.entrySet())
    //$$        {
    //$$            Identifier id = entry.getKey();
    //$$            if (underPath(id.getPath(), startingPath) && filter.test(id))
    //$$            {
    //$$                byte[] bytes = entry.getValue();
    //$$                result.put(id, List.of(new Resource(this.dummyPack, () -> new java.io.ByteArrayInputStream(bytes))));
    //$$            }
    //$$        }
    //$$        return result;
    //$$    }
    //#endif

    @Override
    public java.util.stream.Stream<PackResources> listPacks()
    {
        return java.util.stream.Stream.empty();
    }
}
