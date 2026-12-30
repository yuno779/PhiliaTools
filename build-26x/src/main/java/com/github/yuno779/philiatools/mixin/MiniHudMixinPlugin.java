package com.github.yuno779.philiatools.mixin;

import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Skips the MiniHUD toggle mixins when MiniHUD is not installed, so PhiliaTools
 * stays a fully optional add-on and never crashes without it.
 */
public final class MiniHudMixinPlugin implements IMixinConfigPlugin
{
    private static final Logger LOGGER = LogManager.getLogger("PhiliaTools");
    private static final String QUICK_SHULKER_MOD = "quickshulker";
    private static final String MINIHUD_DATA_STORAGE = "fi.dy.masa.minihud.util.DataStorage";
    private static final String LITEMATICA_DATA_MANAGER = "fi.dy.masa.litematica.data.EntityDataManager";
    private static final String LITEMATICA_VERIFIER = "fi.dy.masa.litematica.schematic.verifier.SchematicVerifier";
    private static final String LITEMATICA_CHUNK_RENDERER = "fi.dy.masa.litematica.render.schematic.ChunkRendererSchematicVbo";
    private static final String QUICK_SHULKER_CLIENT = "net.kyrptonaught.quickshulker.client.ClientUtil";
    private static final String LPCTOOLS_OLD_RUNNER = "lpctools.tools.fillingAssistant.PlaceBlockTick";
    private static final String LPCTOOLS_NEW_RUNNER = "lpctools.tools.fillingAssistant.FillingAssistantRunner";
//#if MC<260100
//$$     private static final String SODIUM_CONTEXT = "net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext";
//#else
    // 26.x 尚未对第三方区块渲染器做验证，不加载可选兼容入口，始终走原版渲染路径
    private static final String SODIUM_CONTEXT = "";
//#endif
    private static boolean sodiumPresent;
    private static boolean miniHudPresent;
    private static boolean litematicaPresent;
    private static boolean litematicaVerifierPresent;
    private static boolean litematicaRendererPresent;
    private static boolean quickShulkerPresent;
    private static boolean lpcToolsOldPresent;
    private static boolean lpcToolsNewPresent;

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
        litematicaVerifierPresent = isPresent(LITEMATICA_VERIFIER);
        litematicaRendererPresent = isPresent(LITEMATICA_CHUNK_RENDERER);
        quickShulkerPresent = FabricLoader.getInstance().isModLoaded(QUICK_SHULKER_MOD)
                || isPresent(QUICK_SHULKER_CLIENT);
        lpcToolsOldPresent = isPresent(LPCTOOLS_OLD_RUNNER);
        lpcToolsNewPresent = isPresent(LPCTOOLS_NEW_RUNNER);
        sodiumPresent = isPresent(SODIUM_CONTEXT);
    }

    @Override
    public String getRefMapperConfig()
    {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName)
    {
        if (mixinClassName.endsWith("BedrockFaceCullCompatMixin"))
        {
            return sodiumPresent;
        }
        if (mixinClassName.endsWith("MiniHudDataStorageMixin")
                || mixinClassName.endsWith("MiniHudDataManagerMixin"))
        {
            return miniHudPresent;
        }
        if (mixinClassName.endsWith("LitematicaToggleMixin"))
        {
            return litematicaPresent;
        }
        if (mixinClassName.endsWith("SnowLayerVerifierMixin"))
        {
            return litematicaVerifierPresent;
        }
        if (mixinClassName.endsWith("SnowLayerOverlayMixin"))
        {
            return litematicaRendererPresent;
        }
        if (mixinClassName.endsWith("LpcHandRestockOldMixin")
                || mixinClassName.endsWith("LpcOldFillingAssistantMixin")
                || mixinClassName.endsWith("LpcOldAntiSpawnerMixin")
                || mixinClassName.endsWith("LpcOldLiquidCleanerMixin")
                || mixinClassName.endsWith("LpcOldFillingGuiGuardMixin")
                || mixinClassName.endsWith("LpcOldLiquidGuiGuardMixin"))
        {
            boolean apply = quickShulkerPresent && lpcToolsOldPresent;
            return apply;
        }
        if (mixinClassName.endsWith("LpcHandRestockNewMixin")
                || mixinClassName.endsWith("LpcNewFillingAssistantMixin")
                || mixinClassName.endsWith("LpcNewSpawnProoferMixin")
                || mixinClassName.endsWith("LpcNewLiquidGuiGuardMixin"))
        {
            boolean apply = quickShulkerPresent && lpcToolsNewPresent;
            return apply;
        }
        if (mixinClassName.endsWith("LpcContainerPacketMixin")
                || mixinClassName.endsWith("LpcAutoShulkerScreenMixin"))
        {
            boolean apply = quickShulkerPresent && (lpcToolsOldPresent || lpcToolsNewPresent);
            return apply;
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
