package com.github.yuno779.philiatools.util;

import java.io.InputStream;
import java.util.Set;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * A no-op {@link PackResources} used only to satisfy the {@code Resource}
 * wrapper around our classpath data files. RegistryDataLoader reads the
 * InputStream directly and never touches pack metadata.
 */
public final class DummyPackResources implements PackResources
{
    @Override
    public IoSupplier<InputStream> getRootResource(String... parts)
    {
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id)
    {
        return null;
    }

    @Override
    public void listResources(PackType type, String prefix, String suffix, ResourceOutput output)
    {
    }

    @Override
    public Set<String> getNamespaces(PackType type)
    {
        return Set.of();
    }

    @Override
    public <T> T getMetadataSection(MetadataSectionSerializer<T> type)
    {
        return null;
    }

    @Override
    public PackLocationInfo location()
    {
        return new PackLocationInfo("philiatools-data",
                net.minecraft.network.chat.Component.literal("philiatools-data"),
                PackSource.BUILT_IN,
                java.util.Optional.empty());
    }

    @Override
    public void close()
    {
    }
}
