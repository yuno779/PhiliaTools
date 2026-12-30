package com.github.yuno779.philiatools.config;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.google.common.collect.ImmutableList;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import com.github.yuno779.philiatools.Reference;
import com.github.yuno779.philiatools.PhiliaTools;
import fi.dy.masa.malilib.config.ConfigUtils;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigHandler;
import fi.dy.masa.malilib.config.options.ConfigBlockStateList;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.config.options.ConfigColor;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import fi.dy.masa.malilib.config.options.ConfigString;
import fi.dy.masa.malilib.util.FileUtils;

public class Configs implements IConfigHandler
{
    public static final Configs INSTANCE = new Configs();

    public static final class Features
    {
        // Every feature is OFF by default. With this mod installed and no
        // manual opt-in the game behaves exactly like vanilla.
        public static final ConfigBooleanHotkeyed FLIGHT = toggle("flightEnabled", false);
        public static final ConfigBooleanHotkeyed MINING_SPEED = toggle("miningSpeedEnabled", false);
        public static final ConfigBooleanHotkeyed MINING_SPEED_ANY_GAME_MODE = toggle("miningSpeedAnyGameMode", false);
        public static final ConfigBooleanHotkeyed PATH_PLACE = toggle("pathPlaceEnabled", false);
        public static final ConfigBooleanHotkeyed PATH_PLACE_PREDICT = toggle("pathPlacePredict", false);
        public static final ConfigBooleanHotkeyed MOVE_MODE = toggle("moveModeEnabled", false);
        public static final ConfigBooleanHotkeyed WATER_INFO = toggle("waterInfoEnabled", false);
        public static final ConfigBooleanHotkeyed TRIDENT_INFO = toggle("tridentInfoEnabled", false);
        public static final ConfigBooleanHotkeyed SERVER_LIST_REFRESH = toggle("serverListRefreshEnabled", false);
        public static final ConfigBooleanHotkeyed SKIN_DOWNLOAD = toggle("skinDownloadEnabled", false);
        public static final ConfigBooleanHotkeyed BLOCK_MAP_ART = toggle("blockMapArtEnabled", false);
        // Feature A: use the vanilla structure debug subscription + a user-supplied
        // seed so MiniHUD can show structure boxes WITHOUT ServUX. When a real
        // ServUX server is detected this bridge stays completely out of the way.
        public static final ConfigBooleanHotkeyed MINIHUD_SEED_FIX = toggle("minihudSeedFixEnabled", false);

        // Feature B: remember the user's Litematica entity-sync toggle so it
        // stays on across servers. Fully independent of the MiniHUD feature.
        public static final ConfigBooleanHotkeyed LITEMATICA_SYNC_FIX = toggle("litematicaSyncFixEnabled", false);

        // Masa mod 列表展示：标题界面右上角列出已加载的 masa 系 Mod 与作者。
        // 默认开启，与主功能「默认全关」的约定不同——这是纯展示、无副作用。
        public static final ConfigBooleanHotkeyed MASA_MOD_LIST = toggle("masaModList", true);

        // 显示已开启功能：一个 HUD 覆盖层，列出 masa 全家桶所有已开启的
        // 布尔开关。筛选条件（全部 / 非默认）在「通用」页调整。
        public static final ConfigBooleanHotkeyed SHOW_ENABLED_FEATURES = toggle("showEnabledFeatures", false);
        public static final ConfigOptionList SHOW_ENABLED_FEATURES_FILTER = new ConfigOptionList(
                "showEnabledFeaturesFilter", EnabledFeaturesFilter.ALL).apply(Reference.CONFIG_PREFIX_GENERIC);

        // 更好的船：抬高船的 maxUpStep，让船能跨过 1 格高方块并从水里开上岸。
        public static final ConfigBooleanHotkeyed BETTER_BOAT = toggle("betterBoatEnabled", false);
        // 更好的游泳：水中静止漂浮，不被水流冲走、不自动下沉，但仍会被气泡柱推动。
        public static final ConfigBooleanHotkeyed BETTER_SWIM = toggle("betterSwimEnabled", false);
        // 防被推动：客户端忽略与其他实体的挤动和攻击击退。
        public static final ConfigBooleanHotkeyed NO_PUSH = toggle("noPushEnabled", false);
        // 更好的飞行：手持烟花右键一键鞘翅起飞，背包有鞘翅时自动换装。
        public static final ConfigBooleanHotkeyed BETTER_FLIGHT = toggle("betterFlightEnabled", false);
        // 高亮掉落物：给周围的掉落物描边高亮（原版光灵箭那种），仅客户端可见。
        public static final ConfigBooleanHotkeyed HIGHLIGHT_DROPS = toggle("highlightDropsEnabled", false);
        // 显示玩家位置：屏幕四周显示其他玩家的方向、头像与距离。
        public static final ConfigBooleanHotkeyed SHOW_PLAYER_POSITIONS = toggle("showPlayerPositionsEnabled", false);
        // 客户端视野/UI/移动辅助开关，全部默认关闭。
        public static final ConfigBooleanHotkeyed DISABLE_VIEW_OBSTRUCTION = toggle("disableViewObstructionEnabled", false);
        public static final ConfigBooleanHotkeyed DISABLE_VIEW_DISTORTION = toggle("disableViewDistortionEnabled", false);
        public static final ConfigBooleanHotkeyed BETTER_DAMAGE_SHAKE = toggle("betterDamageShakeEnabled", false);
        public static final ConfigBooleanHotkeyed REMOVE_GUI_BACKGROUND = toggle("removeGuiBackgroundEnabled", false);
        public static final ConfigBooleanHotkeyed PORTAL_GUI = toggle("portalGuiEnabled", false);
        public static final ConfigBooleanHotkeyed DISABLE_SLOWDOWN = toggle("disableSlowdownEnabled", false);
        public static final ConfigBooleanHotkeyed DISABLE_SLOWDOWN_ENHANCED = toggle("disableSlowdownEnhancedEnabled", false);
        public static final ConfigBooleanHotkeyed WALK_ON_SURFACE = toggle("walkOnSurfaceEnabled", false);
        // 单人免伤：多人模式下选项名标黄，功能本身不生效。
        public static final ConfigBooleanHotkeyed IMMUNE_ALL_DAMAGE =
                new ConfigBooleanHotkeyedSinglePlayer("immuneAllDamageEnabled", false, "")
                        .apply(Reference.CONFIG_PREFIX_GENERIC);

        // 快速挖掘：四种互斥算法，开关默认关闭。模式与倍率在「通用」页调整。
        public static final ConfigBooleanHotkeyed QUICK_MINE = toggle("quickMineEnabled", false);
        public static final ConfigOptionList QUICK_MINE_MODE = new ConfigOptionList(
                "quickMineMode", QuickMineMode.NORMAL).apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final ConfigDouble QUICK_MINE_MULTIPLIER = new ConfigDouble(
                "quickMineMultiplier", 1.4, 0.1, 10.0)
                .apply(Reference.CONFIG_PREFIX_GENERIC);

        // LPCTools quick-shulker support. Soft dependency: the switch is red
        // and inert unless both LPCTools and Quick Shulker are installed.
        public static final ConfigBooleanHotkeyed LPC_TOOLS_QUICK_SHULKER =
                new ConfigBooleanHotkeyedLpcQuickShulker("lpcToolsQuickShulkerSupport", false, "")
                        .apply(Reference.CONFIG_PREFIX_GENERIC);

        // LPCTools status HUD: only shows data when LPCTools is installed and
        // the user explicitly enables it. Layout follows Litematica-Printer-Hana
        // (AGPL-3.0), but no printer or LPCTools class is linked at compile time.
        public static final ConfigBooleanHotkeyed LPC_TOOLS_GUI =
                new ConfigBooleanHotkeyedLpcTools("lpcToolsGui", false, "")
                        .apply(Reference.CONFIG_PREFIX_GENERIC);

        // LPCTools GUI placement/size sliders. Kept at the top of the General
        // page so the overlay can be moved and scaled without touching the
        // printer's own settings.
        public static final ConfigInteger LPC_GUI_X =
                new ConfigInteger("lpcGuiX", 10, 0, 4096)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final ConfigInteger LPC_GUI_Y =
                new ConfigInteger("lpcGuiY", 80, 0, 4096)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final ConfigInteger LPC_GUI_SCALE =
                new ConfigInteger("lpcGuiScale", 100, 50, 200)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);

        // General-page parameters for the LPCTools quick-shulker bridge.
        public static final ConfigInteger LPC_QUICK_SHULKER_COOLDOWN =
                new ConfigInteger("lpcQuickShulkerCooldown", 20, 0, 600)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final ConfigInteger LPC_QUICK_SHULKER_TIMEOUT =
                new ConfigInteger("lpcQuickShulkerTimeout", 160, 20, 600)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final ConfigBoolean LPC_QUICK_SHULKER_AUTO_CLOSE =
                new ConfigBoolean("lpcQuickShulkerAutoClose", true)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        // 耐久工具保护:目标手槽拿着耐久工具时先腾空再取料。默认关闭,
        // 因为它不是「等待补料」卡住的根因,只作为可选保护。
        public static final ConfigBoolean LPC_QUICK_SHULKER_DURABLE_GUARD =
                new ConfigBoolean("lpcQuickShulkerDurableGuard", false)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        // 耐久保护阈值:物品剩余耐久 < 该值才视为需要保护的工具。
        public static final ConfigInteger LPC_QUICK_SHULKER_DURABLE_THRESHOLD =
                new ConfigInteger("lpcQuickShulkerDurableThreshold", 200, 0, 2000)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        // 禁止任何有耐久的物品被快捷盒取料换入盒子。与上面的阈值开关独立:
        // 这个开关只看「是否有耐久」,不看剩余耐久值。默认关闭。
        public static final ConfigBoolean LPC_QUICK_SHULKER_NO_DURABLE_IN_BOX =
                new ConfigBoolean("lpcQuickShulkerNoDurableInBox", false)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);

        // 内部持久化状态：记录用户在投影里对「实体数据同步」的手动意图。
        // 不显示在设置界面，但要随配置一起保存，以跨会话遵守"手动关闭一直保持关闭"。
        public static final ConfigBoolean LITEMATICA_SYNC_INTENT =
                new ConfigBoolean("litematicaEntitySyncIntent", false)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);

        // 内部持久化状态：结构类型开关是否已完成一次性初始化。
        // 首次启用功能时打开全部结构类型让框可见；之后永不触碰，
        // 用户在 MiniHUD 里关掉的类型会一直保持关闭。
        public static final ConfigBoolean MINIHUD_TYPES_INITIALIZED =
                new ConfigBoolean("minihudTypesInitialized", false)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);

        public static final ConfigString MINIHUD_SEED = new ConfigString("minihudSeed", "")
                .apply(Reference.CONFIG_PREFIX_GENERIC);

        // 显示玩家位置：标记离屏幕边缘的距离（像素），在「通用」页调整。
        public static final ConfigInteger SHOW_PLAYER_POSITIONS_EDGE_DISTANCE =
                new ConfigInteger("showPlayerPositionsEdgeDistance", 16, 0, 200)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);

        // 世吞运维助手：客户端穿墙线框高亮指定方块。默认关闭。
        public static final ConfigBooleanHotkeyed WORLD_ASSIST =
                toggle("worldAssistEnabled", false);

        // 水墙保护：禁止在流动水中放置方块，避免破坏水墙或堵塞水道。默认关闭。
        // 水源格不受限制，仍可正常放置。
        public static final ConfigBooleanHotkeyed WATER_WALL_PROTECTION =
                toggle("waterWallProtectionEnabled", false);

        // 修复 TechnicalUtilities 无法验证原理图。未安装投影或 TU 时开关标红且无效。
        public static final ConfigBooleanHotkeyed VERIFY_COMPAT =
                new ConfigBooleanHotkeyedVerifyCompat("verifyCompatEnabled", false, "")
                        .apply(Reference.CONFIG_PREFIX_GENERIC);

        // 投影屏蔽雪片：验证与渲染时将薄雪层当作空气。未安装投影时开关标红且无效。
        public static final ConfigBooleanHotkeyed SNOW_LAYER_AIR =
                new ConfigBooleanHotkeyedSnowLayerAir("snowLayerAirEnabled", false, "")
                        .apply(Reference.CONFIG_PREFIX_GENERIC);

        // 下落方块预警：高亮范围内高度达到阈值的连续可下落方块柱。默认关闭。
        public static final ConfigBooleanHotkeyed WORLD_ASSIST_FALLING_WARNING =
                toggle("worldAssistFallingWarningEnabled", false);

        // 透明基岩：将基岩显示为带框透明方块。默认关闭。
        public static final ConfigBooleanHotkeyed TRANSPARENT_BEDROCK =
                toggle("transparentBedrockEnabled", false);

        // 世吞运维助手参数（均在「通用」页）。这些值随配置持久化，退出客户端不清空，
        // 只在玩家手动编辑或点击「同步投影选区」时改变。
        // 模式选择：线框模式 / 方块模式，共用同一套命中筛选逻辑，只改变绘制表现。
        public static final ConfigOptionList WORLD_ASSIST_MODE = new ConfigOptionList(
                "worldAssistMode", WorldAssistMode.WIREFRAME).apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final ConfigBlockStateList WORLD_ASSIST_BLOCKS =
                new ConfigBlockStateList("worldAssistBlocks", ImmutableList.of())
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final ConfigBoolean WORLD_ASSIST_FLUIDS =
                new ConfigBoolean("worldAssistFluids", false)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final ConfigString WORLD_ASSIST_RANGE =
                new ConfigString("worldAssistRange", "0,0,0;0,0,0")
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final ConfigBoolean WORLD_ASSIST_TRENCH =
                new ConfigBoolean("worldAssistTrench", false)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final ConfigColor WORLD_ASSIST_COLOR =
                new ConfigColor("worldAssistColor", "0xFFE4E1")
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final ConfigDouble WORLD_ASSIST_LINE_WIDTH =
                new ConfigDouble("worldAssistLineWidth", 2.0, 0.5, 10.0)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final ConfigInteger WORLD_ASSIST_FALLING_HEIGHT =
                new ConfigInteger("worldAssistFallingHeight", 7, 1, 320)
                        .apply(Reference.CONFIG_PREFIX_GENERIC);
        public static final List<ConfigBooleanHotkeyed> TOGGLES = ImmutableList.of(
                FLIGHT, MINING_SPEED, MINING_SPEED_ANY_GAME_MODE, PATH_PLACE, PATH_PLACE_PREDICT,
                MOVE_MODE, WATER_INFO, TRIDENT_INFO, SERVER_LIST_REFRESH,
                SKIN_DOWNLOAD, BLOCK_MAP_ART, MINIHUD_SEED_FIX, LITEMATICA_SYNC_FIX,
                LPC_TOOLS_QUICK_SHULKER, LPC_TOOLS_GUI, QUICK_MINE, SHOW_ENABLED_FEATURES, MASA_MOD_LIST,
                BETTER_BOAT, BETTER_SWIM, NO_PUSH, BETTER_FLIGHT, HIGHLIGHT_DROPS,
                SHOW_PLAYER_POSITIONS,
                DISABLE_VIEW_OBSTRUCTION, DISABLE_VIEW_DISTORTION, BETTER_DAMAGE_SHAKE,
                REMOVE_GUI_BACKGROUND, PORTAL_GUI, DISABLE_SLOWDOWN, DISABLE_SLOWDOWN_ENHANCED,
                WALK_ON_SURFACE, IMMUNE_ALL_DAMAGE, WORLD_ASSIST, WATER_WALL_PROTECTION, VERIFY_COMPAT,
                SNOW_LAYER_AIR, WORLD_ASSIST_FALLING_WARNING, TRANSPARENT_BEDROCK);

        public static final List<IConfigBase> OPTIONS = ImmutableList.of(
                FLIGHT, MINING_SPEED, MINING_SPEED_ANY_GAME_MODE, PATH_PLACE, PATH_PLACE_PREDICT,
                MOVE_MODE, WATER_INFO, TRIDENT_INFO, SERVER_LIST_REFRESH,
                SKIN_DOWNLOAD, BLOCK_MAP_ART, MINIHUD_SEED_FIX, LITEMATICA_SYNC_FIX,
                LPC_TOOLS_QUICK_SHULKER, LPC_TOOLS_GUI, QUICK_MINE, SHOW_ENABLED_FEATURES, MASA_MOD_LIST,
                BETTER_BOAT, BETTER_SWIM, NO_PUSH, BETTER_FLIGHT, HIGHLIGHT_DROPS,
                SHOW_PLAYER_POSITIONS,
                DISABLE_VIEW_OBSTRUCTION, DISABLE_VIEW_DISTORTION, BETTER_DAMAGE_SHAKE,
                REMOVE_GUI_BACKGROUND, PORTAL_GUI, DISABLE_SLOWDOWN, DISABLE_SLOWDOWN_ENHANCED,
                WALK_ON_SURFACE, IMMUNE_ALL_DAMAGE, WORLD_ASSIST, WATER_WALL_PROTECTION, VERIFY_COMPAT,
                SNOW_LAYER_AIR, WORLD_ASSIST_FALLING_WARNING, TRANSPARENT_BEDROCK);

        /** 「禁用」分页：功能名标注为「禁用 XX」的开关（含改名后的禁用GUI背景）。 */
        public static final List<IConfigBase> DISABLE_OPTIONS = ImmutableList.of(
                DISABLE_VIEW_OBSTRUCTION, DISABLE_VIEW_DISTORTION,
                REMOVE_GUI_BACKGROUND, DISABLE_SLOWDOWN, DISABLE_SLOWDOWN_ENHANCED);

        /** 「功能」分页：所有功能开关减去禁用类，避免两栏重复。 */
        public static final List<IConfigBase> FEATURE_OPTIONS = OPTIONS.stream()
                .filter(option -> !DISABLE_OPTIONS.contains(option))
                .collect(ImmutableList.toImmutableList());

        private Features()
        {
        }
    }

    public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.<IConfigBase>builder()
            .addAll(Features.OPTIONS)
            .add(Features.LPC_GUI_X)
            .add(Features.LPC_GUI_Y)
            .add(Features.LPC_GUI_SCALE)
            .add(Features.LPC_QUICK_SHULKER_COOLDOWN)
            .add(Features.LPC_QUICK_SHULKER_TIMEOUT)
            .add(Features.LPC_QUICK_SHULKER_AUTO_CLOSE)
            .add(Features.LPC_QUICK_SHULKER_DURABLE_GUARD)
            .add(Features.LPC_QUICK_SHULKER_DURABLE_THRESHOLD)
            .add(Features.LPC_QUICK_SHULKER_NO_DURABLE_IN_BOX)
            .add(Features.MINIHUD_SEED)
            .add(Features.QUICK_MINE_MODE)
            .add(Features.QUICK_MINE_MULTIPLIER)
            .add(Features.SHOW_ENABLED_FEATURES_FILTER)
            .add(Features.SHOW_PLAYER_POSITIONS_EDGE_DISTANCE)
            .add(Features.WORLD_ASSIST_MODE)
            .add(Features.WORLD_ASSIST_BLOCKS)
            .add(Features.WORLD_ASSIST_FLUIDS)
            .add(Features.WORLD_ASSIST_RANGE)
            .add(Features.WORLD_ASSIST_TRENCH)
            .add(Features.WORLD_ASSIST_COLOR)
            .add(Features.WORLD_ASSIST_LINE_WIDTH)
            .add(Features.WORLD_ASSIST_FALLING_HEIGHT)
            .addAll(Hotkeys.HOTKEY_LIST)
            .build();

    private static final List<IConfigBase> FEATURES_AND_GENERAL = ImmutableList.<IConfigBase>builder()
            .addAll(Features.OPTIONS)
            .add(Features.LPC_GUI_X)
            .add(Features.LPC_GUI_Y)
            .add(Features.LPC_GUI_SCALE)
            .add(Features.LPC_QUICK_SHULKER_COOLDOWN)
            .add(Features.LPC_QUICK_SHULKER_TIMEOUT)
            .add(Features.LPC_QUICK_SHULKER_AUTO_CLOSE)
            .add(Features.LPC_QUICK_SHULKER_DURABLE_GUARD)
            .add(Features.LPC_QUICK_SHULKER_DURABLE_THRESHOLD)
            .add(Features.LPC_QUICK_SHULKER_NO_DURABLE_IN_BOX)
            .add(Features.MINIHUD_SEED)
            .add(Features.QUICK_MINE_MODE)
            .add(Features.QUICK_MINE_MULTIPLIER)
            .add(Features.SHOW_ENABLED_FEATURES_FILTER)
            .add(Features.SHOW_PLAYER_POSITIONS_EDGE_DISTANCE)
            .add(Features.LITEMATICA_SYNC_INTENT)
            .add(Features.MINIHUD_TYPES_INITIALIZED)
            .add(Features.WORLD_ASSIST_MODE)
            .add(Features.WORLD_ASSIST_BLOCKS)
            .add(Features.WORLD_ASSIST_FLUIDS)
            .add(Features.WORLD_ASSIST_RANGE)
            .add(Features.WORLD_ASSIST_TRENCH)
            .add(Features.WORLD_ASSIST_COLOR)
            .add(Features.WORLD_ASSIST_LINE_WIDTH)
            .add(Features.WORLD_ASSIST_FALLING_HEIGHT)
            .add(Features.WATER_WALL_PROTECTION)
            .add(Features.VERIFY_COMPAT)
            .add(Features.SNOW_LAYER_AIR)
            .build();

    /**
     * Feature toggles are ConfigBooleanHotkeyed so MaLiLib renders the familiar
     * "toggle | hotkey editor | reset" row layout used by Tweakeroo and friends.
     * Hotkeys are empty by default - they only work once the user binds one.
     */
    private static ConfigBooleanHotkeyed toggle(String name, boolean defaultValue)
    {
        return new ConfigBooleanHotkeyed(name, defaultValue, "").apply(Reference.CONFIG_PREFIX_GENERIC);
    }

    @Override
    public void load()
    {
        Path configFile = FileUtils.getConfigDirectoryAsPath().resolve(Reference.CONFIG_FILE);

        if (!Files.exists(configFile) || !Files.isRegularFile(configFile))
        {
            return;
        }

        try (Reader reader = Files.newBufferedReader(configFile))
        {
            JsonElement element = JsonParser.parseReader(reader);

            if (element != null && element.isJsonObject())
            {
                JsonObject root = element.getAsJsonObject();
                // 兼容旧版本写出的 "Features" 分组，新文件按 Masa 系规范使用 "Generic"。
                String genericKey = root.has("Generic") ? "Generic" : "Features";
                ConfigUtils.readConfigBase(root, genericKey, FEATURES_AND_GENERAL);
                ConfigUtils.readConfigBase(root, "Hotkeys", Hotkeys.HOTKEY_LIST);
            }
        }
        catch (Exception e)
        {
            PhiliaTools.LOGGER.error("Failed to load configs from '{}'", configFile, e);
        }
    }

    @Override
    public void save()
    {
        Path dir = FileUtils.getConfigDirectoryAsPath();

        try
        {
            Files.createDirectories(dir);
            JsonObject root = new JsonObject();
            ConfigUtils.writeConfigBase(root, "Generic", FEATURES_AND_GENERAL);
            ConfigUtils.writeConfigBase(root, "Hotkeys", Hotkeys.HOTKEY_LIST);

            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            try (Writer writer = Files.newBufferedWriter(dir.resolve(Reference.CONFIG_FILE)))
            {
                gson.toJson(root, writer);
            }
        }
        catch (Exception e)
        {
            PhiliaTools.LOGGER.error("Failed to save configs to '{}'", dir, e);
        }
    }
}
