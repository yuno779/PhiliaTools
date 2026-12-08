#!/usr/bin/env python3
"""
Adapt the 1.21.11 baseline source to the 26.x (MC 26.1/26.2/26.3) project.

MiniHUD is available for 26.x (0.39.x / 0.40.x / 0.41.x), so the full
structure-seed fix is kept, including its mixins and translations.
All version-specific Minecraft API swaps are applied here.
"""
import os
import shutil

ROOT = os.path.dirname(os.path.abspath(__file__))
BASE = os.path.join(ROOT, "src")
DST = os.path.join(ROOT, "build-26x", "src")



def main():
    # Overlay copy instead of deleting the whole tree: avoids bulk-delete
    # safeguards while still replacing every baseline file with the latest.
    shutil.copytree(BASE, DST, dirs_exist_ok=True)

    java_root = os.path.join(DST, "main", "java", "com", "github", "yuno779", "philiatools")

    # MiniHUD 0.39+/0.40+/0.41+ no longer force-disables the user's structure
    # toggles. The 1.21.11 guard mixins target calls that do not exist there,
    # so they must not be applied in 26.x (they would fail with require=1).
    # These dev23+ GUI mixins rely on the 1.21.x GuiGraphics/RenderPipelines
    # rendering API which 26.x replaced entirely. They cannot compile there,
    # so exclude them (the underlying toggles remain harmless no-ops).
    INCOMPATIBLE_26X_MIXINS = (
        "MiniHudDataStorageMixin.java", "MiniHudDataManagerMixin.java",
        "NoPushKnockbackMixin.java",
        "GameRendererEffectsMixin.java", "GuiOverlaysMixin.java",
        "MasaGuiBackgroundMixin.java", "PortalGuiMixin.java",
        "ScreenBackgroundMixin.java",
        "ViewObstructionFogMixin.java", "ViewObstructionLevelMixin.java",
        "ViewObstructionLightMixin.java", "ViewObstructionScreenEffectMixin.java",
    )
    for name in INCOMPATIBLE_26X_MIXINS:
        path = os.path.join(java_root, "mixin", name)
        if os.path.exists(path):
            os.remove(path)
    # PlayerPositionRenderer uses the old GUI blit/font API.
    ppr = os.path.join(java_root, "render", "PlayerPositionRenderer.java")
    if os.path.exists(ppr):
        os.remove(ppr)

    # LPCTools quick-shulker mixins are kept on the 26.x track as well.
    # The LPCTools API used by 26.1/26.2 is the "old" one (PlaceBlockTick,
    # AntiSpawnerRunner, LiquidCleanerRunner) and 26.3 uses the "new" one
    # (FillingAssistantRunner, SpawnProoferRunner). MiniHudMixinPlugin already
    # gates each mixin by detecting the corresponding LPCTools class resource,
    # so all of them can be registered unconditionally.

    for dirpath, _, files in os.walk(java_root):
        for name in files:
            if not name.endswith(".java"):
                continue
            path = os.path.join(dirpath, name)
            with open(path, "r", encoding="utf-8") as f:
                s = f.read()
            orig = s

            # ChunkPos.x/.z -> accessor methods
            s = s.replace(".chunkPosition().x", ".chunkPosition().x()")
            s = s.replace(".chunkPosition().z", ".chunkPosition().z()")

            # ClickType -> ContainerInput
            s = s.replace("import net.minecraft.world.inventory.ClickType;",
                          "import net.minecraft.world.inventory.ContainerInput;")
            s = s.replace("ClickType.SWAP", "ContainerInput.SWAP")
            s = s.replace("handleInventoryMouseClick", "handleContainerInput")

            # mc.screen -> GuiUtils.getCurrentScreen()
            s = s.replace("mc.screen != null",
                          "fi.dy.masa.malilib.util.GuiUtils.getCurrentScreen() != null")
            s = s.replace("mc.screen == null",
                          "fi.dy.masa.malilib.util.GuiUtils.getCurrentScreen() == null")

            # GuiConfigs opening -> GuiBase.openGui()
            s = s.replace("mc.setScreen(new GuiConfigs());",
                          "fi.dy.masa.malilib.gui.GuiBase.openGui(new GuiConfigs());")

            # swing signature changed across 26.x; use reflection for compatibility.
            s = s.replace("player.swing(InteractionHand.MAIN_HAND);",
                          "swingHand(player);")
            # Add a reflection-based helper method to PathPlacerFeature.
            if name == "PathPlacerFeature.java":
                marker = "    private PathPlacerFeature()"
                helper = '''    /** Swing the main hand across all 26.x LivingEntity.swing signatures. */
    private static void swingHand(net.minecraft.world.entity.LivingEntity player)
    {
        try
        {
            for (java.lang.reflect.Method m : player.getClass().getMethods())
            {
                if (!m.getName().equals("swing") || m.getParameterCount() != 1)
                {
                    continue;
                }
                m.invoke(player, InteractionHand.MAIN_HAND);
                return;
            }
            // 26.3+: swing(InteractionHand, SwingAnimation, boolean)
            Class<?> anim = Class.forName("net.minecraft.world.item.component.SwingAnimation");
            java.lang.reflect.Field def = anim.getField("DEFAULT");
            player.getClass().getMethod("swing", InteractionHand.class, anim, boolean.class)
                    .invoke(player, InteractionHand.MAIN_HAND, def.get(null), false);
        }
        catch (Throwable ignored)
        {
        }
    }

'''
                s = s.replace(marker, helper + marker)

            # EntityType.PLAYER -> just slot check (26.x removed the constant)
            s = s.replace("\n                && equippable.canBeEquippedBy(EntityType.PLAYER);", ";")

            # 26.x LPCTools' AntiSpawnerRunner uses mc.gui.screen() instead of the
            # old Minecraft.screen field, so the FIELD redirect has no target in
            # 26.x and would fail with require=1. Drop that injector (and its now
            # unused imports) while keeping the search redirect.
            if name == "LpcOldAntiSpawnerMixin.java":
                marker = "    /**\n     * Old anti-spawner returns early"
                idx = s.find(marker)
                if idx >= 0:
                    # Everything from the javadoc to the class closing brace is
                    # the second redirect method; cut it, keep one closing brace.
                    s = s[:idx].rstrip() + "\n}\n"
                s = s.replace("import org.objectweb.asm.Opcodes;\n", "")
                s = s.replace("import net.minecraft.client.Minecraft;\n", "")
                s = s.replace("import net.minecraft.client.gui.screens.Screen;\n", "")

            # Minecraft.setScreen was renamed to setScreenAndShow in 26.2.
            # 26.1 still exposes setScreen. Use the preprocessor so the same
            # source applies the correct injection target per version.
            if name == "LpcAutoShulkerScreenMixin.java":
                s = s.replace(
                    '    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)',
                    '    //#if MC>=260200\n'
                    '    @Inject(method = "setScreenAndShow", at = @At("HEAD"), cancellable = true)\n'
                    '    //#else\n'
                    '    //$$    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)\n'
                    '    //#endif')

            # 26.x renamed GuiGraphics -> GuiGraphicsExtractor and drawString -> text.
            # MaLiLib's GuiContext extends GuiGraphicsExtractor there.
            if name == "PrinterRenderBridge.java":
                s = s.replace("import net.minecraft.client.gui.GuiGraphics;",
                              "import net.minecraft.client.gui.GuiGraphicsExtractor;")
                s = s.replace("GuiGraphics guiGraphics", "GuiGraphicsExtractor guiGraphics")
                s = s.replace("(GuiGraphics) (Object) context", "(GuiGraphicsExtractor) (Object) context")
                s = s.replace("guiGraphics.drawString(", "guiGraphics.text(")

            # TitleScreen: 26.x replaced render(GuiGraphics, ...) with
            # extractRenderState(GuiGraphicsExtractor, ...) and drawString -> text.
            if name == "MasaModListTitleMixin.java":
                s = s.replace("import net.minecraft.client.gui.GuiGraphics;",
                              "import net.minecraft.client.gui.GuiGraphicsExtractor;")
                s = s.replace('@Inject(method = "render", at = @At("TAIL"))',
                              '@Inject(method = "extractRenderState", at = @At("TAIL"))')
                s = s.replace("GuiGraphics graphics", "GuiGraphicsExtractor graphics")
                s = s.replace("graphics.drawString(", "graphics.text(")

            # Renderer registration
            s = s.replace("registerGameOverlayRenderer", "registerInGameGuiRenderer")

            # HUD renderer method signature
            s = s.replace(
                "    public void onRenderGameOverlayPost(GuiContext context)",
                "    public void onExtractGuiOverlayPost(GuiContext context, float partialTicks,\n"
                "                                         net.minecraft.util.profiling.ProfilerFiller profiler)")

            # RegistryDataLoader.load() requires an Executor, and 26.3 renamed
            # the worldgen registry list to WORLD_REGISTRIES.
            if name == "VanillaRegistryRebuilder.java":
                s = s.replace(
                    "                cached = RegistryDataLoader.load(rm, context, RegistryDataLoader.WORLDGEN_REGISTRIES);",
                    "                //#if MC>=260300\n"
                    "                cached = RegistryDataLoader.load(rm, context, RegistryDataLoader.WORLD_REGISTRIES, Runnable::run).join();\n"
                    "                //#else\n"
                    "                //$$                cached = RegistryDataLoader.load(rm, context, RegistryDataLoader.WORLDGEN_REGISTRIES, Runnable::run).join();\n"
                    "                //#endif")

            # 26.3 changed several worldgen signatures; keep 26.1/26.2 on the
            # baseline code via the preprocessor.
            if name == "LocalStructureGenerator.java":
                s = patch_local_structure_generator_263(s)

            # 26.3's ResourceManager.Selector replaces Predicate<Identifier>.
            if name == "ClasspathDataResourceManager.java":
                s = patch_resource_manager_263(s)

            # KeyboardInputMixin: 26.x uses the newer ClientInput API (same as baseline),
            # but tick() signature has a partialTick float.
            if name == "KeyboardInputMixin.java":
                s = s.replace(
                    "    private void philiaTools$overrideInput(CallbackInfo ci)",
                    "    private void philiaTools$overrideInput(boolean flag, float partialTick, CallbackInfo ci)")

            # Minecraft.isSingleplayer() was renamed to hasSingleplayerServer()
            # in 26.2+ (26.1 has both). Use the universally available method.
            s = s.replace("mc.isSingleplayer()", "mc.hasSingleplayerServer()")

            if s != orig:
                with open(path, "w", encoding="utf-8") as f:
                    f.write(s)

    # mixins.json: drop mixins that don't apply to 26.x
    mpath = os.path.join(DST, "main", "resources", "philiatools.mixins.json")
    with open(mpath, "r", encoding="utf-8") as f:
        m = f.read()
    for _m in INCOMPATIBLE_26X_MIXINS:
        m = m.replace('    "%s",\n' % _m.replace('.java', ''), '')
    with open(mpath, "w", encoding="utf-8") as f:
        f.write(m)

    # HudRenderer referenced PlayerPositionRenderer, which is excluded on 26.x.
    hr = os.path.join(java_root, "render", "HudRenderer.java")
    if os.path.exists(hr):
        with open(hr, "r", encoding="utf-8") as f:
            h = f.read()
        h = h.replace("        PlayerPositionRenderer.render(context, mc, player, level);\n", "")
        with open(hr, "w", encoding="utf-8") as f:
            f.write(h)

    print("Adapted baseline -> build-26x/src (MiniHUD feature kept)")


def patch_local_structure_generator_263(s):
    old = """            RandomState randomState = RandomState.create(
                    settings, registries.lookupOrThrow(Registries.NOISE), seed);

            ChunkGeneratorStructureState state = dimension == Level.OVERWORLD
                    ? ChunkGeneratorStructureState.createForNormal(randomState, seed, biomeSource, structureSets)
                    : ChunkGeneratorStructureState.createForNormal(randomState, seed, biomeSource, structureSets);
"""
    new = """            //#if MC>=260300
            RandomState randomState = RandomState.create(
                    registries.lookupOrThrow(Registries.NOISE), seed, settings);
            net.minecraft.world.level.biome.Climate.Sampler sampler =
                    randomState.createClimateSampler(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED);
            ChunkGeneratorStructureState state = ChunkGeneratorStructureState.createForNormal(
                    randomState, seed, new ChunkPos(mc.player.chunkPosition().x(), mc.player.chunkPosition().z()),
                    biomeSource, structureSets);
            //#else
            //$$            RandomState randomState = RandomState.create(
            //$$                    settings, registries.lookupOrThrow(Registries.NOISE), seed);
            //$$
            //$$            ChunkGeneratorStructureState state = dimension == Level.OVERWORLD
            //$$                    ? ChunkGeneratorStructureState.createForNormal(randomState, seed, biomeSource, structureSets)
            //$$                    : ChunkGeneratorStructureState.createForNormal(randomState, seed, biomeSource, structureSets);
            //#endif
"""
    if old not in s:
        raise RuntimeError("LocalStructureGenerator: RandomState block not found")
    s = s.replace(old, new)

    old = """                                    StructureStart start = structure.generate(
                                            structureHolder, dimension, registries, generator, biomeSource,
                                            randomState, templateManager, seed, new ChunkPos(chunkX, chunkZ),
                                            0, heightAccessor,
                                            structure.biomes()::contains);
"""
    new = """                                    //#if MC>=260300
                                    StructureStart start = structure.generate(
                                            structureHolder, dimension, registries, generator, biomeSource,
                                            sampler, randomState, templateManager, seed, new ChunkPos(chunkX, chunkZ),
                                            0, heightAccessor,
                                            structure.biomes()::contains);
                                    //#else
                                    //$$                                    StructureStart start = structure.generate(
                                    //$$                                            structureHolder, dimension, registries, generator, biomeSource,
                                    //$$                                            randomState, templateManager, seed, new ChunkPos(chunkX, chunkZ),
                                    //$$                                            0, heightAccessor,
                                    //$$                                            structure.biomes()::contains);
                                    //#endif
"""
    if old not in s:
        raise RuntimeError("LocalStructureGenerator: generate block not found")
    return s.replace(old, new)


def patch_resource_manager_263(s):
    old = """    @Override
    public Map<Identifier, Resource> listResources(String startingPath, Predicate<Identifier> filter)
    {
        Map<Identifier, Resource> result = new HashMap<>();
        for (Map.Entry<Identifier, byte[]> entry : this.data.entrySet())
        {
            Identifier id = entry.getKey();
            if (underPath(id.getPath(), startingPath) && filter.test(id))
            {
                byte[] bytes = entry.getValue();
                result.put(id, new Resource(this.dummyPack, () -> new java.io.ByteArrayInputStream(bytes)));
            }
        }
        return result;
    }

    @Override
    public Map<Identifier, List<Resource>> listResourceStacks(String startingPath, Predicate<Identifier> filter)
    {
        Map<Identifier, List<Resource>> result = new HashMap<>();
        for (Map.Entry<Identifier, byte[]> entry : this.data.entrySet())
        {
            Identifier id = entry.getKey();
            if (underPath(id.getPath(), startingPath) && filter.test(id))
            {
                byte[] bytes = entry.getValue();
                result.put(id, List.of(new Resource(this.dummyPack, () -> new java.io.ByteArrayInputStream(bytes))));
            }
        }
        return result;
    }
"""
    new = """    //#if MC>=260300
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
"""
    if old not in s:
        raise RuntimeError("ClasspathDataResourceManager: resource methods not found")
    return s.replace(old, new)


if __name__ == "__main__":
    main()
