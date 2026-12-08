#!/usr/bin/env python3
"""
Adapt the 1.21.11 baseline source to older 1.21.X versions.
Copies root src/ into a target version and applies version-specific API swaps.
This is a build-time helper; not shipped in the mod jar.
"""
import os
import shutil
import sys

ROOT = os.path.dirname(os.path.abspath(__file__))
BASE = os.path.join(ROOT, "src")

def adapt(target_dir, version):
    src_dst = os.path.join(target_dir, "src")

    # These helpers carry deep per-version API differences that generic regex
    # swaps cannot cover. Snapshot them from the version's CURRENT adapted src
    # before the overlay copy, then restore them at the end. No external backup
    # directory is needed - the source tree itself is the source of truth.
    REGISTRY_HELPERS = ("LocalStructureGenerator.java", "CombinedRegistryAccess.java",
                        "VanillaRegistryRebuilder.java", "DummyPackResources.java",
                        "ClasspathDataResourceManager.java")
    saved_helpers = {}
    for name in REGISTRY_HELPERS:
        p = os.path.join(src_dst, "main", "java", "com", "github", "yuno779",
                         "philiatools", "util", name)
        if os.path.isfile(p):
            with open(p, "r", encoding="utf-8") as f:
                saved_helpers[name] = f.read()

    # Overlay copy instead of deleting the whole tree: keeps stale files out of
    # the way while avoiding bulk-delete safeguards in sandboxed environments.
    shutil.copytree(BASE, src_dst, dirs_exist_ok=True)


    java_root = os.path.join(src_dst, "main", "java")
    for dirpath, _, files in os.walk(java_root):
        for name in files:
            if not name.endswith(".java"):
                continue
            path = os.path.join(dirpath, name)
            with open(path, "r", encoding="utf-8") as f:
                s = f.read()
            orig = s

            # ---- 1.21 ~ 1.21.9: Identifier -> ResourceLocation ----------------
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5", "1.21.6", "1.21.9"):
                s = s.replace("net.minecraft.resources.Identifier", "net.minecraft.resources.ResourceLocation")
                s = s.replace("Identifier.fromNamespaceAndPath", "ResourceLocation.fromNamespaceAndPath")
                s = s.replace("Identifier.parse", "ResourceLocation.tryParse")
                s = s.replace("Identifier.tryParse", "ResourceLocation.tryParse")
                s = s.replace("Identifier", "ResourceLocation")
                # ResourceKey.identifier() -> .location()
                s = s.replace(".identifier()", ".location()")

            # ---- ThrownTrident package move (1.21.11 moved it) ----------------
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5", "1.21.6", "1.21.9"):
                s = s.replace("net.minecraft.world.entity.projectile.arrow.ThrownTrident",
                              "net.minecraft.world.entity.projectile.ThrownTrident")

            # ---- AbstractBoat package move (1.21.11 moved it into .boat) ------
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5", "1.21.6", "1.21.9"):
                s = s.replace("net.minecraft.world.entity.vehicle.boat.AbstractBoat",
                              "net.minecraft.world.entity.vehicle.AbstractBoat")

            # ---- Camera.entity() accessor -> getEntity() on older versions ----
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5", "1.21.6", "1.21.9"):
                s = s.replace("camera.entity()", "camera.getEntity()")

            # ================= dev23~dev42 new-feature adaptations =============

            # ---- PlayerSkin moved to world.entity.player only in 1.21.9+ -----
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5", "1.21.6"):
                s = s.replace("import net.minecraft.world.entity.player.PlayerSkin;",
                              "import net.minecraft.client.resources.PlayerSkin;")

            # ---- FogRenderer package (fog sub-package added in 1.21.6) -------
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5"):
                s = s.replace("import net.minecraft.client.renderer.fog.FogRenderer;",
                              "import net.minecraft.client.renderer.FogRenderer;")

            # ---- PlayerSkin.texture() instead of body().texturePath() --------
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5", "1.21.6"):
                s = s.replace("skin.body().texturePath()", "skin.texture()")

            # ---- MobEffects: SLOWNESS -> MOVEMENT_SLOWDOWN before 1.21.5 -----
            if version in ("1.21", "1.21.2", "1.21.4"):
                s = s.replace("MobEffects.SLOWNESS", "MobEffects.MOVEMENT_SLOWDOWN")

            # ---- RenderPipelines/GuiGraphics.blit: added in 1.21.5 -----------
            # Before 1.21.5 GuiGraphics.blit takes Function<ResourceLocation,RenderType>
            # and there is no RenderPipelines class. Adapt the renderer to the
            # legacy RenderType.guiTextured pipeline form.
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5"):
                # PlayerPositionRenderer: replace RenderPipeline field/import with
                # a Function<ResourceLocation,RenderType> pointing at guiTextured.
                s = s.replace("import com.mojang.blaze3d.pipeline.RenderPipeline;\n", "")
                s = s.replace("import net.minecraft.client.renderer.RenderPipelines;\n", "")
                s = s.replace(
                    "private static final RenderPipeline PIPELINE = RenderPipelines.GUI_TEXTURED;",
                    "private static final java.util.function.Function<net.minecraft.resources.ResourceLocation, net.minecraft.client.renderer.RenderType> PIPELINE = net.minecraft.client.renderer.RenderType::guiTextured;")
                # GuiOverlaysMixin vignette: RenderType has no vignette() factory in
                # these versions; reuse gui() so the red overlay still renders.
                s = s.replace("import net.minecraft.client.renderer.RenderPipelines;\n", "")
                s = s.replace("RenderPipelines.VIGNETTE", "net.minecraft.client.renderer.RenderType::guiTextured")

            # ---- GuiGraphics.pose(): Matrix3x2fStack from 1.21.6 -------------
            # Before 1.21.6 pose() returns PoseStack (3-arg translate, pushPose/
            # popPose, rotateZ instead of rotate).
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5"):
                s = s.replace("gui.pose().pushMatrix()", "gui.pose().pushPose()")
                s = s.replace("gui.pose().popMatrix()", "gui.pose().popPose()")
                s = s.replace("gui.pose().translate(x, y);", "gui.pose().translate(x, y, 0.0F);")
                s = s.replace(
                    "gui.pose().rotate(rotation);",
                    "gui.pose().mulPose(new org.joml.Quaternionf().fromAxisAngleDeg(\n"
                    "                    new org.joml.Vector3f(0.0F, 0.0F, 1.0F), (float) Math.toDegrees(rotation)));")

            # ---- ARGB utility: added in 1.21.2 -------------------------------
            if version in ("1.21",):
                s = s.replace("import net.minecraft.util.ARGB;\n", "")
                s = s.replace(
                    "int color = ARGB.colorFromFloat(1.0F, 0.0F, strength, strength);",
                    "int color = (0xFF << 24)\n"
                    "                | ((int) (strength * 255.0F) << 16)\n"
                    "                | ((int) (strength * 255.0F) << 8);")

            # ---- InsideBlockEffectApplier: added in 1.21.5 -------------------
            # WebBlock.entityInside signature differs; drop the source-level
            # cobweb mixin (covered by NoSlowdownEntityMixin makeStuckInBlock).
            if version in ("1.21", "1.21.2", "1.21.4"):
                s = s.replace("import net.minecraft.world.entity.InsideBlockEffectApplier;\n", "")
                s = s.replace(
                    "private void philiaTools$noCobwebSlow(BlockState state, Level level, BlockPos pos,\n"
                    "                                          Entity entity, InsideBlockEffectApplier effectApplier,\n"
                    "                                          boolean falling, CallbackInfo ci)",
                    "private void philiaTools$noCobwebSlow(BlockState state, Level level, BlockPos pos,\n"
                    "                                          Entity entity, CallbackInfo ci)")

            # ---- outlineColor on render state: added in 1.21.5 ---------------
            # The RenderState highlighter mixin cannot apply; the main
            # HighlightDropsMixin still handles glowing. Stub this mixin out.
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5", "1.21.6") and name == "HighlightDropsRenderStateMixin.java":
                s = '''package com.github.yuno779.philiatools.mixin;

/** Legacy stub: outlineColor is unavailable on old EntityRenderState.
 *  Highlighting is handled by HighlightDropsMixin instead. */
public abstract class HighlightDropsRenderStateMixin
{
}
'''

            # ---- 1.21.0 old input system: no keyPresses/ClientInput ----------
            if version in ("1.21",):
                s = s.replace("player.input.keyPresses", "player.input")
                s = s.replace("keys.jump()", "keys.jumping")
                s = s.replace("keys.shift()", "keys.shiftKeyDown")
                s = s.replace("keys.forward()", "keys.forwardImpulse > 0.0F")
                s = s.replace("!player.input.forward()", "!(player.input.forwardImpulse > 0.0F)")
                s = s.replace("player.input.forward()", "(player.input.forwardImpulse > 0.0F)")
                s = s.replace(
                    "import net.minecraft.client.player.ClientInput;\n", "")
                # KeyboardInputMixin's special-case body (further below) already
                # uses the old Input fields; skip generic keyPresses swap on it.
                if name == "KeyboardInputMixin.java":
                    s = s.replace("input.keyPresses = ", "input.input = ")

                # 1.21.0 has Boat (no AbstractBoat), and Entity.getYRot()/getXRot()
                # have no partial-tick overload.
                s = s.replace("net.minecraft.world.entity.vehicle.AbstractBoat",
                              "net.minecraft.world.entity.vehicle.Boat")
                s = s.replace("AbstractBoat", "Boat")
                s = s.replace("self.getYRot(partial)", "self.getYRot()")
                s = s.replace("self.getXRot(partial)", "self.getXRot()")

                # 1.21.0 GuiGraphics.blit has no RenderPipeline/Function parameter.
                # Simplify the vignette blit to the plain 6-arg form (no tint).
                if name == "GuiOverlaysMixin.java":
                    s = s.replace(
                        "graphics.blit(net.minecraft.client.renderer.RenderType::guiTextured, PHILIA_VIGNETTE,\n"
                        "                0, 0, 0.0F, 0.0F, width, height, width, height, color);",
                        "graphics.blit(PHILIA_VIGNETTE, 0, 0, 0.0F, 0.0F, width, height, width, height);")

                # 1.21.0: simplify PlayerPositionRenderer face blit to the 8-arg
                # legacy form and drop the RenderPipeline constant entirely.
                if name == "PlayerPositionRenderer.java":
                    s = s.replace(
                        "private static final java.util.function.Function<net.minecraft.resources.ResourceLocation, net.minecraft.client.renderer.RenderType> PIPELINE = net.minecraft.client.renderer.RenderType::guiTextured;\n",
                        "")
                    s = s.replace(
                        "gui.blit(PIPELINE, skin, x, y, 8.0F, 8.0F,\n"
                        "                FACE_SIZE, FACE_SIZE, FACE_PIXELS, FACE_PIXELS,\n"
                        "                SKIN_TEX_SIZE, SKIN_TEX_SIZE, tint);",
                        "gui.blit(skin, x, y, 8.0F, 8.0F,\n"
                        "                FACE_SIZE, FACE_SIZE, SKIN_TEX_SIZE, SKIN_TEX_SIZE);")
                    s = s.replace(
                        "gui.blit(PIPELINE, skin, x, y, 40.0F, 8.0F,\n"
                        "                FACE_SIZE, FACE_SIZE, FACE_PIXELS, FACE_PIXELS,\n"
                        "                SKIN_TEX_SIZE, SKIN_TEX_SIZE, tint);",
                        "gui.blit(skin, x, y, 40.0F, 8.0F,\n"
                        "                FACE_SIZE, FACE_SIZE, SKIN_TEX_SIZE, SKIN_TEX_SIZE);")

            # ---- malilib < 0.27: no GuiContext / IConfigGuiAllTab -------------
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5", "1.21.6", "1.21.9"):
                s = s.replace("import fi.dy.masa.malilib.render.GuiContext;",
                              "import net.minecraft.client.gui.GuiGraphics;")
                s = s.replace("GuiContext", "GuiGraphics")
                # IConfigGuiAllTab: older malilib lacks it; drop interface + ALL tab
                s = s.replace("import fi.dy.masa.malilib.gui.interfaces.IConfigGuiAllTab;\n", "")
                s = s.replace(" implements IConfigGuiAllTab", "")
                s = s.replace("ALL      (IConfigGuiAllTab.getTranslationKey()),",
                              "ALL      (\"philiatools.gui.button.config_gui.all\"),")
                # Old GuiConfigsBase has no useAllTab()/getAllConfigs() to override.
                s = s.replace("    @Override\n    public boolean useAllTab()",
                              "    public boolean useAllTab()")
                s = s.replace("    @Override\n    public List<ConfigOptionWrapper> getAllConfigs()",
                              "    public List<ConfigOptionWrapper> getAllConfigs()")

            # ---- LocalPlayer.gameMode() only exists from 1.21.5 ---------------
            # Older versions store it in Minecraft.gameMode (MultiPlayerGameMode).
            if version in ("1.21", "1.21.2", "1.21.4"):
                s = s.replace("player.gameMode()",
                              "net.minecraft.client.Minecraft.getInstance().gameMode.getPlayerMode()")

            # ---- ClientboundContainerSetContentPacket accessors ---------------
            # 1.21~1.21.4 use getContainerId()/getItems(); 1.21.5+ use containerId()/items().
            if version in ("1.21", "1.21.2", "1.21.4"):
                s = s.replace("packet.containerId()", "packet.getContainerId()")
                s = s.replace("packet.items()", "packet.getItems()")

            # ---- Inventory selected slot --------------------------------------
            # 1.21~1.21.4 expose public field `selected`; 1.21.5+ have getters.
            if version in ("1.21", "1.21.2", "1.21.4"):
                s = s.replace("player.getInventory().getSelectedSlot()",
                              "player.getInventory().selected")
                s = s.replace("player.getInventory().setSelectedSlot(spare)",
                              "player.getInventory().selected = spare")

            # ---- GuiGraphics.pose(): PoseStack until 1.21.5, Matrix3x2f from 1.21.6
            # PoseStack has pushPose/popPose and 3-arg translate/scale.
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5"):
                s = s.replace("guiGraphics.pose().pushMatrix()", "guiGraphics.pose().pushPose()")
                s = s.replace("guiGraphics.pose().popMatrix()", "guiGraphics.pose().popPose()")
                s = s.replace("guiGraphics.pose().translate((float) x, (float) y);",
                              "guiGraphics.pose().translate((float) x, (float) y, 0.0F);")
                s = s.replace("guiGraphics.pose().scale(scale, scale);",
                              "guiGraphics.pose().scale(scale, scale, 1.0F);")

            # ---- getPlayerInfoIgnoreCase only exists from 1.21.9 --------------
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5", "1.21.6"):
                s = s.replace("connection.getPlayerInfoIgnoreCase(name)",
                              "connection.getPlayerInfo(name)")

            # ---- authlib <=6.x: GameProfile.getProperties() not properties() --
            if version in ("1.21", "1.21.2", "1.21.4", "1.21.5", "1.21.6"):
                s = s.replace("profile.properties()", "profile.getProperties()")

            # ---- MobEffects renamed in 1.21.5 --------------------------------
            if version in ("1.21", "1.21.2", "1.21.4"):
                s = s.replace("MobEffects.HASTE", "MobEffects.DIG_SPEED")
                s = s.replace("MobEffects.MINING_FATIGUE", "MobEffects.DIG_SLOWDOWN")

            # ---- Equippable component vs ArmorItem (only 1.21.0) -------------
            if version in ("1.21",):
                s = s.replace(
                    "        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);\n"
                    "        return equippable != null && equippable.slot() == EquipmentSlot.CHEST\n"
                    "                && equippable.canBeEquippedBy(EntityType.PLAYER);",
                    "        return stack.getItem() instanceof net.minecraft.world.item.ArmorItem armor\n"
                    "                && armor.getEquipmentSlot() == EquipmentSlot.CHEST;")
                s = s.replace("import net.minecraft.world.item.equipment.Equippable;\n", "")
                s = s.replace("import net.minecraft.core.component.DataComponents;\n", "")

            # ---- getNonEquipmentItems() only exists from 1.21.5 --------------
            if version in ("1.21", "1.21.2", "1.21.4"):
                s = s.replace("player.getInventory().getNonEquipmentItems()",
                              "player.getInventory().items")

            # ---- DynamicTexture: 1.21.5+ has (name, NativeImage) ctor ---------
            if version in ("1.21", "1.21.2", "1.21.4"):
                s = s.replace(
                    "new DynamicTexture(() -> Reference.MOD_ID + \":blocked_map\", image)",
                    "new DynamicTexture(image)")

            # ---- 1.21.0/1.21.2: older worldgen + pack APIs -------------------
            if version in ("1.21", "1.21.2"):
                # Structure.generate(RegistryAccess, ChunkGenerator, BiomeSource,
                #   RandomState, StructureTemplateManager, long, ChunkPos, int,
                #   LevelHeightAccessor, Predicate) - no Holder/Structure prefix.
                s = s.replace(
                    "                                    StructureStart start = structure.generate(\n"
                    "                                            structureHolder, dimension, registries, generator, biomeSource,\n"
                    "                                            randomState, templateManager, seed, new ChunkPos(chunkX, chunkZ),\n"
                    "                                            0, heightAccessor,\n"
                    "                                            structure.biomes()::contains);",
                    "                                    StructureStart start = structure.generate(\n"
                    "                                            registries, generator, biomeSource,\n"
                    "                                            randomState, templateManager, seed, new ChunkPos(chunkX, chunkZ),\n"
                    "                                            0, heightAccessor,\n"
                    "                                            structure.biomes()::contains);")
                # PackResources.getMetadataSection uses MetadataSectionSerializer
                s = s.replace("import net.minecraft.server.packs.metadata.MetadataSectionType;",
                              "import net.minecraft.server.packs.metadata.MetadataSectionSerializer;")
                s = s.replace("public <T> T getMetadataSection(MetadataSectionType<T> type)",
                              "public <T> T getMetadataSection(MetadataSectionSerializer<T> type)")

                # ---- LocalStructureGenerator: 1.21.0 registry/worldgen API ---
                # lookupOrThrow returns RegistryLookup in 1.21.0's RegistryAccess;
                # the code needs a concrete Registry -> use registryOrThrow().
                s = s.replace("registries.lookupOrThrow(Registries.STRUCTURE_SET)",
                              "registries.registryOrThrow(Registries.STRUCTURE_SET)")
                s = s.replace("registries.lookupOrThrow(Registries.NOISE_SETTINGS)",
                              "registries.registryOrThrow(Registries.NOISE_SETTINGS)")
                s = s.replace("registries.lookupOrThrow(Registries.BIOME)",
                              "registries.registryOrThrow(Registries.BIOME)")
                s = s.replace("registries.lookupOrThrow(Registries.NOISE)",
                              "registries.registryOrThrow(Registries.NOISE)")
                s = s.replace("registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)",
                              "registries.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)")
                s = s.replace("registries.lookupOrThrow(Registries.BLOCK)",
                              "registries.registryOrThrow(Registries.BLOCK)")
                # createForNormal wants HolderLookup<StructureSet>; cast Registry.
                s = s.replace("createForNormal(randomState, seed, biomeSource, structureSets)",
                              "createForNormal(randomState, seed, biomeSource, (net.minecraft.core.HolderLookup<StructureSet>) structureSets)")
                # Registry.get(ResourceLocation) returns T in 1.21.0, not Optional.
                # Use getHolder() so we still get a Holder.Reference.
                s = s.replace(
                    "        java.util.Optional<Holder.Reference<NoiseGeneratorSettings>> holder =\n"
                    "                registry.get(ResourceLocation.tryParse(preset));\n"
                    "        if (holder.isPresent())\n"
                    "        {\n"
                    "            return holder.get();\n"
                    "        }",
                    "        java.util.Optional<Holder.Reference<NoiseGeneratorSettings>> holder =\n"
                    "                registry.getHolder(ResourceLocation.tryParse(preset));\n"
                    "        if (holder.isPresent())\n"
                    "        {\n"
                    "            return holder.get();\n"
                    "        }")
                s = s.replace(
                    "        java.util.Optional<Holder.Reference<NoiseGeneratorSettings>> holder =\n"
                    "                registry.getOptional(ResourceLocation.tryParse(preset));",
                    "        java.util.Optional<Holder.Reference<NoiseGeneratorSettings>> holder =\n"
                    "                registry.getHolder(ResourceLocation.tryParse(preset));")
                # params.get(ResourceLocation) -> use getHolder(ResourceKey)
                s = s.replace(
                    "            java.util.Optional<Holder.Reference<net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList>> preset =\n"
                    "                    params.get(ResourceLocation.tryParse(presetName));",
                    "            java.util.Optional<Holder.Reference<net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList>> preset =\n"
                    "                    params.getHolder(net.minecraft.resources.ResourceKey.create(\n"
                    "                            net.minecraft.core.registries.Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST,\n"
                    "                            ResourceLocation.tryParse(presetName)));")
                s = s.replace(
                    "            java.util.Optional<Holder.Reference<net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList>> preset =\n"
                    "                    params.getOptional(net.minecraft.resources.ResourceKey.create(\n"
                    "                            net.minecraft.core.registries.Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST,\n"
                    "                            ResourceLocation.tryParse(presetName)));",
                    "            java.util.Optional<Holder.Reference<net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList>> preset =\n"
                    "                    params.getHolder(net.minecraft.resources.ResourceKey.create(\n"
                    "                            net.minecraft.core.registries.Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST,\n"
                    "                            ResourceLocation.tryParse(presetName)));")
                # RandomState.create 2nd arg wants HolderGetter<NoiseParameters>
                s = s.replace(
                    "            RandomState randomState = RandomState.create(\n"
                    "                    settings, registries.registryOrThrow(Registries.NOISE), seed);",
                    "            RandomState randomState = RandomState.create(\n"
                    "                    settings, (net.minecraft.core.HolderGetter<net.minecraft.world.level.levelgen.synth.NormalNoise.NoiseParameters>) registries.registryOrThrow(Registries.NOISE), seed);")
                # StructureTemplateManager 4th arg wants HolderGetter<Block>
                s = s.replace(
                    "                    registries.registryOrThrow(Registries.BLOCK));",
                    "                    (net.minecraft.core.HolderGetter<net.minecraft.world.level.block.Block>) registries.registryOrThrow(Registries.BLOCK));")

                # ---- VanillaRegistryRebuilder: 1.21.0 has simpler load API ---
                # 1.21.0 RegistryDataLoader.load takes (ResourceManager, RegistryAccess, List)
                # and there is no loadTagsForExistingRegistries/buildUpdatedLookups.
                s = s.replace(
                    "                var pendingTags = net.minecraft.tags.TagLoader\n"
                    "                        .loadTagsForExistingRegistries(rm, staticLayer);\n"
                    "                List<HolderLookup.RegistryLookup<?>> context =\n"
                    "                        net.minecraft.tags.TagLoader.buildUpdatedLookups(staticLayer, pendingTags);\n"
                    "                cached = RegistryDataLoader.load(rm, context, RegistryDataLoader.WORLDGEN_REGISTRIES);",
                    "                cached = RegistryDataLoader.load(rm, staticLayer, RegistryDataLoader.WORLDGEN_REGISTRIES);")

                # ---- CombinedRegistryAccess: 1.21.0 RegistryAccess needs registry() -
                if name == "CombinedRegistryAccess.java":
                    s = s.replace(
                        "    @Override\n"
                        "    public <E> Optional<Registry<E>> lookup(ResourceKey<? extends Registry<? extends E>> key)\n"
                        "    {\n"
                        "        Optional<Registry<E>> fromPrimary = this.primary.lookup(key);\n"
                        "        if (fromPrimary.isPresent())\n"
                        "        {\n"
                        "            return fromPrimary;\n"
                        "        }\n"
                        "        return this.fallback.lookup(key);\n"
                        "    }",
                        "    @Override\n"
                        "    public <E> Optional<Registry<E>> registry(ResourceKey<? extends Registry<? extends E>> key)\n"
                        "    {\n"
                        "        Optional<Registry<E>> fromPrimary = this.primary.registry(key);\n"
                        "        if (fromPrimary.isPresent())\n"
                        "        {\n"
                        "            return fromPrimary;\n"
                        "        }\n"
                        "        return this.fallback.registry(key);\n"
                        "    }")

            # ---- 1.21.0: old input system (KeyboardInput extends Input) -------
            if version in ("1.21",):
                if name == "KeyboardInputMixin.java":
                    s = '''package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.feature.MovementFeature;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;

/** 1.21.0 uses the old client-side Input fields. */
@Mixin(KeyboardInput.class)
public class KeyboardInputMixin
{
    @Inject(method = "tick", at = @At("TAIL"))
    private void philiaTools$overrideInput(boolean flag, float partialTick, CallbackInfo ci)
    {
        Input input = (Input) (Object) this;
        boolean forcedJump = MovementFeature.consumeForcedJump();
        boolean swimming = MovementFeature.isSwimmingActive();

        if (forcedJump || swimming)
        {
            input.jumping = true;
        }
    }
}
'''
                # 1.21.0 has no MapRenderState; map blocking hooks MapRenderer.render
                elif name == "MapRendererMixin.java":
                    s = '''package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.config.Configs;
import net.minecraft.client.gui.MapRenderer;

/** 1.21.0: no MapRenderState; cancel map rendering when blocking is on. */
@Mixin(MapRenderer.class)
public class MapRendererMixin
{
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void philiaTools$onRenderMap(com.mojang.blaze3d.vertex.PoseStack poseStack,
                                          net.minecraft.client.renderer.MultiBufferSource buffers,
                                          net.minecraft.world.level.saveddata.maps.MapId mapId,
                                          net.minecraft.world.level.saveddata.maps.MapItemSavedData mapData,
                                          boolean hideDecorations, int light, CallbackInfo ci)
    {
        if (Configs.Features.BLOCK_MAP_ART.getBooleanValue())
        {
            ci.cancel();
        }
    }
}
'''
                elif name == "MapArtBlocker.java":
                    s = '''package com.github.yuno779.philiatools.util;

/**
 * 1.21.0 stub: map art blocking is implemented directly in MapRendererMixin
 * (which cancels map rendering). This class is kept for API parity.
 */
public final class MapArtBlocker
{
    private MapArtBlocker()
    {
    }
}
'''

            if s != orig:
                with open(path, "w", encoding="utf-8") as f:
                    f.write(s)

    # Restore the version-adapted helpers AFTER all text replacements so the
    # generic swaps (Identifier, registry calls, ...) never touch them.
    for name, content in saved_helpers.items():
        d = os.path.join(java_root, "com", "github", "yuno779", "philiatools", "util", name)
        with open(d, "w", encoding="utf-8") as f:
            f.write(content)
    print(f"Adapted {version} -> {src_dst}")

if __name__ == "__main__":
    version = sys.argv[1]
    target = os.path.join(ROOT, "versions", version)
    adapt(target, version)
