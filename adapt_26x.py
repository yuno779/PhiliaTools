#!/usr/bin/env python3
"""
Adapt the 1.21.11 baseline source to the 26.x (MC 26.1/26.2/26.3) project.

26.x has no MiniHUD dependency, so the MiniHUD structure-seed feature is
removed there; everything else (default-off config, hotkeys, skin download,
map-art blocker, Litematica sync fix, GUI tabs, translations) is kept.
All version-specific Minecraft API swaps are applied here.
"""
import os
import shutil

ROOT = os.path.dirname(os.path.abspath(__file__))
BASE = os.path.join(ROOT, "src")
DST = os.path.join(ROOT, "build-26x", "src")

# Classes that depend on MiniHUD (not available in the 26.x project)
DROP = {
    "LocalStructureGenerator.java", "VanillaRegistryRebuilder.java",
    "ClasspathDataResourceManager.java", "DummyPackResources.java",
    "CombinedRegistryAccess.java", "MiniHudBridge.java",
    "MiniHudToggleGuard.java", "MiniHudDataStorageMixin.java",
    "MiniHudDataManagerMixin.java", "MiniHudMixinPlugin.java",
}


def main():
    if os.path.isdir(DST):
        shutil.rmtree(DST)
    shutil.copytree(BASE, DST)

    java_root = os.path.join(DST, "main", "java", "com", "github", "yuno779", "philiatools")

    # Drop MiniHUD-only classes
    for dirpath, _, files in os.walk(java_root):
        for name in files:
            if name in DROP:
                os.remove(os.path.join(dirpath, name))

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

            # Renderer registration
            s = s.replace("registerGameOverlayRenderer", "registerInGameGuiRenderer")

            # HUD renderer method signature
            s = s.replace(
                "    public void onRenderGameOverlayPost(GuiContext context)",
                "    public void onExtractGuiOverlayPost(GuiContext context, float partialTicks,\n"
                "                                         net.minecraft.util.profiling.ProfilerFiller profiler)")

            # KeyboardInputMixin: 26.x uses the newer ClientInput API (same as baseline),
            # but tick() signature has a partialTick float.
            if name == "KeyboardInputMixin.java":
                s = s.replace(
                    "    private void philiaTools$overrideInput(CallbackInfo ci)",
                    "    private void philiaTools$overrideInput(boolean flag, float partialTick, CallbackInfo ci)")

            # ClientTicks: strip MiniHUD structure-generation block
            if name == "ClientTicks.java":
                s = strip_minihud_ticks(s)

            # Configs: strip MiniHUD options (feature absent in 26.x)
            if name == "Configs.java":
                s = strip_minihud_config(s)

            # GuiConfigs: GENERAL tab had only the MiniHUD seed -> empty list
            if name == "GuiConfigs.java":
                s = s.replace(
                    "            // 通用目前只有 MiniHUD 世界种子。\n"
                    "            return ConfigOptionWrapper.createFor(List.<IConfigBase>of(Configs.Features.MINIHUD_SEED));",
                    "            // No general options in the 26.x build.\n"
                    "            return ConfigOptionWrapper.createFor(java.util.Collections.emptyList());")

            # mixins.json: drop MiniHUD mixins + plugin
            if s != orig:
                with open(path, "w", encoding="utf-8") as f:
                    f.write(s)

    # mixins.json cleanup
    mpath = os.path.join(DST, "main", "resources", "philiatools.mixins.json")
    with open(mpath, "r", encoding="utf-8") as f:
        m = f.read()
    m = m.replace('  "plugin": "com.github.yuno779.philiatools.mixin.MiniHudMixinPlugin",\n', '')
    m = m.replace('    "MiniHudDataStorageMixin",\n', '')
    m = m.replace('    "MiniHudDataManagerMixin",\n', '')
    with open(mpath, "w", encoding="utf-8") as f:
        f.write(m)

    # Language files: remove MiniHUD-only keys
    for lang in ("zh_cn.json", "en_us.json"):
        lp = os.path.join(DST, "main", "resources", "assets", "philiatools", "lang", lang)
        if os.path.exists(lp):
            with open(lp, "r", encoding="utf-8") as f:
                t = f.read()
            lines = [ln for ln in t.splitlines(True)
                     if "minihudSeed" not in ln and "minihudSeedFix" not in ln]
            with open(lp, "w", encoding="utf-8") as f:
                f.writelines(lines)

    print("Adapted baseline -> build-26x/src (MiniHUD feature stripped)")


def strip_minihud_ticks(s):
    # Remove imports
    s = s.replace("import com.github.yuno779.philiatools.util.LocalStructureGenerator;\n", "")
    s = s.replace("import com.github.yuno779.philiatools.util.MiniHudBridge;\n", "")
    s = s.replace("import java.util.List;\n", "")
    s = s.replace("import java.util.concurrent.CompletableFuture;\n", "")
    # Remove fields
    s = s.replace("    private CompletableFuture<List<LocalStructureGenerator.GeneratedStructure>> pendingGeneration = null;\n", "")
    for line in [
        "    private static final int REGEN_CHUNK_THRESHOLD = 8;",
        "    private static final int SEARCH_RADIUS_CHUNKS = 32;",
        "    private long generatedSeed = Long.MIN_VALUE;",
        "    private int generatedCenterX = Integer.MIN_VALUE;",
        "    private int generatedCenterZ = Integer.MIN_VALUE;",
    ]:
        s = s.replace(line + "\n", "")
    # Reset block on leaving world
    s = s.replace("                MiniHudBridge.clearStructures();\n", "")
    for line in [
        "                this.pendingGeneration = null;",
        "                this.generatedSeed = Long.MIN_VALUE;",
        "                this.generatedCenterX = Integer.MIN_VALUE;",
        "                this.generatedCenterZ = Integer.MIN_VALUE;",
    ]:
        s = s.replace(line + "\n", "")
    # Replace the whole MiniHUD section (from feature A comment to end of method)
    marker = "        // ------------------------------------------------------------------\n        // Feature A \"minihud结构种子设定\""
    idx = s.find(marker)
    if idx >= 0:
        # find the final closing brace of the method (last "    }\n}" in file)
        end = s.rfind("\n}")
        s = s[:idx] + "    }\n}" + s[end + 2:]
    return s


def strip_minihud_config(s):
    s = s.replace('        public static final ConfigBooleanHotkeyed MINIHUD_SEED_FIX = toggle("minihudSeedFixEnabled", false);\n', "")
    # MINIHUD_TYPES_INITIALIZED is a 3-line declaration with preceding comment
    s = s.replace(
        "        // 内部持久化状态：结构类型开关是否已完成一次性初始化。\n"
        "        // 首次启用功能时打开全部结构类型让框可见；之后永不触碰，\n"
        "        // 用户在 MiniHUD 里关掉的类型会一直保持关闭。\n"
        "        public static final ConfigBoolean MINIHUD_TYPES_INITIALIZED =\n"
        "                new ConfigBoolean(\"minihudTypesInitialized\", false)\n"
        "                        .apply(Reference.CONFIG_PREFIX_GENERIC);\n\n", "")
    s = s.replace(
        "        public static final ConfigString MINIHUD_SEED = new ConfigString(\"minihudSeed\", \"\")\n"
        "                .apply(Reference.CONFIG_PREFIX_GENERIC);\n\n", "")
    s = s.replace("MINIHUD_SEED_FIX, LITEMATICA_SYNC_FIX)", "LITEMATICA_SYNC_FIX)")
    s = s.replace("            .add(Features.MINIHUD_SEED)\n", "")
    s = s.replace("            .add(Features.MINIHUD_TYPES_INITIALIZED)\n", "")
    return s


if __name__ == "__main__":
    main()
