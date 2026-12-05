package com.github.yuno779.philiatools.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;

/**
 * A {@link RegistryAccess} that looks up registries in {@code primary} first
 * and falls back to {@code fallback}. Used to combine the vanilla-rebuilt
 * worldgen registries (primary) with the multiplayer client's synced registries
 * (fallback, provides built-in registries such as BLOCK).
 */
public final class CombinedRegistryAccess implements RegistryAccess
{
    private final RegistryAccess primary;
    private final RegistryAccess fallback;
    private final List<RegistryEntry<?>> entries;

    private CombinedRegistryAccess(RegistryAccess primary, RegistryAccess fallback)
    {
        this.primary = primary;
        this.fallback = fallback;

        Map<ResourceKey<? extends Registry<?>>, RegistryEntry<?>> merged = new LinkedHashMap<>();
        fallback.registries().forEach(e -> merged.put(e.key(), e));
        primary.registries().forEach(e -> merged.put(e.key(), e)); // primary wins
        this.entries = List.copyOf(merged.values());
    }

    public static CombinedRegistryAccess of(RegistryAccess primary, RegistryAccess fallback)
    {
        return new CombinedRegistryAccess(primary, fallback);
    }

    @Override
    public <E> Optional<Registry<E>> registry(ResourceKey<? extends Registry<? extends E>> key)
    {
        Optional<Registry<E>> fromPrimary = this.primary.registry(key);
        if (fromPrimary.isPresent())
        {
            return fromPrimary;
        }
        return this.fallback.registry(key);
    }

    @Override
    public Stream<RegistryEntry<?>> registries()
    {
        return this.entries.stream();
    }
}
