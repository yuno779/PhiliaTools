package com.github.yuno779.philiatools.mixin;

import java.util.List;
import java.util.Set;

import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Skips the MiniHUD toggle mixins when MiniHUD is not installed, so PhiliaTools
 * stays a fully optional add-on and never crashes without it.
 */
public final class MiniHudMixinPlugin implements IMixinConfigPlugin
{
    private static final String MINIHUD_DATA_STORAGE = "fi.dy.masa.minihud.util.DataStorage";
    private static final String LITEMATICA_DATA_MANAGER = "fi.dy.masa.litematica.data.EntityDataManager";
    private static boolean miniHudPresent;
    private static boolean litematicaPresent;

    /**
     * Check presence by looking up the .class RESOURCE only.
     * Never call Class.forName here: even with initialize=false it links the
     * class and loads every interface it implements. EntityDataManager
     * implements malilib's IDataSyncer, which made that interface "loaded too
     * early" and crashed other mods' mixins (carpet-tis-addition) during
     * preLaunch.
     */
    private static boolean isPresent(String className)
    {
        try
        {
            String resource = className.replace('.', '/') + ".class";
            ClassLoader loader = MiniHudMixinPlugin.class.getClassLoader();
            return loader != null && loader.getResource(resource) != null;
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    @Override
    public void onLoad(String mixinPackage)
    {
        miniHudPresent = isPresent(MINIHUD_DATA_STORAGE);
        litematicaPresent = isPresent(LITEMATICA_DATA_MANAGER);
    }

    @Override
    public String getRefMapperConfig()
    {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName)
    {
        if (mixinClassName.endsWith("MiniHudDataStorageMixin")
                || mixinClassName.endsWith("MiniHudDataManagerMixin"))
        {
            return miniHudPresent;
        }
        if (mixinClassName.endsWith("LitematicaToggleMixin"))
        {
            return litematicaPresent;
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets)
    {
    }

    @Override
    public List<String> getMixins()
    {
        return null;
    }

    @Override
    public void preApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                         String mixinClassName, IMixinInfo mixinInfo)
    {
    }

    @Override
    public void postApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                          String mixinClassName, IMixinInfo mixinInfo)
    {
    }
}
