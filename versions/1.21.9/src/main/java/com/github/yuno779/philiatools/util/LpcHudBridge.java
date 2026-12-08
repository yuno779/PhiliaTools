package com.github.yuno779.philiatools.util;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.github.yuno779.philiatools.config.Configs;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Read-only bridge for the "LPCTools GUI" overlay.
 *
 * <p>LPCTools stays a soft dependency: every access goes through reflection
 * and every failure falls back to an idle overlay instead of loading an
 * optional class. The HUD layout follows Litematica-Printer-Hana (AGPL-3.0),
 * but all displayed values come from LPCTools itself.</p>
 */
public final class LpcHudBridge
{
    private static final String RESTOCK_TEST = "lpctools.util.HandRestock$IRestockTest";
    private static final String HAND_RESTOCK = "lpctools.util.HandRestock";

    private static Snapshot snapshot = Snapshot.IDLE;

    private LpcHudBridge()
    {
    }

    /** 取当前语言的原文后自行格式化，保留 %s / %d 等占位符。 */
    private static String tr(String key, Object... args)
    {
        return String.format(Locale.ROOT, Language.getInstance().getOrDefault(key), args);
    }

    public static final class Snapshot
    {
        public final boolean available;
        public final boolean active;
        public final String function;
        public final String shortFunction;
        public final long tick;
        public final boolean missingMaterial;
        public final boolean waitingForBox;
        public final double speedPerTick;

        private Snapshot(boolean available, boolean active, String function, String shortFunction,
                         long tick, boolean missingMaterial, boolean waitingForBox, double speedPerTick)
        {
            this.available = available;
            this.active = active;
            this.function = function;
            this.shortFunction = shortFunction;
            this.tick = tick;
            this.missingMaterial = missingMaterial;
            this.waitingForBox = waitingForBox;
            this.speedPerTick = speedPerTick;
        }

        static final Snapshot IDLE = new Snapshot(false, false,
                tr("philiatools.hud.lpc.idle"), tr("philiatools.hud.lpc.idle"),
                0L, false, false, 0.0);

        public String workText()
        {
            return this.active
                    ? tr("philiatools.hud.lpc.running")
                    : tr("philiatools.hud.lpc.idle");
        }

        public String schedulerText()
        {
            return this.active
                    ? tr("philiatools.hud.lpc.runningTick", this.tick)
                    : tr("philiatools.hud.lpc.closed");
        }

        public String statusText()
        {
            if (!this.active)
            {
                return tr("philiatools.hud.lpc.idle");
            }
            if (this.missingMaterial)
            {
                return tr("philiatools.hud.lpc.missingMaterial");
            }
            if (this.waitingForBox)
            {
                return tr("philiatools.hud.lpc.waitingBox");
            }
            return tr("philiatools.hud.lpc.noTarget");
        }

        public boolean isWarning()
        {
            return this.missingMaterial;
        }
    }

    private record ToolSpec(String className, String configField, String speedField,
                            String materialField, String name, String shortName)
    {
    }

    private static final ToolSpec[] TOOLS = {
            new ToolSpec("lpctools.tools.fillingAssistant.FillingAssistant", "FAConfig",
                    "limitPlaceSpeedConfig", "placeableItemsConfig",
                    tr("philiatools.hud.lpc.tool.fillingAssistant"), tr("philiatools.hud.lpc.tool.filling")),
            new ToolSpec("lpctools.tools.tilingTool.TilingTool", "TTConfig",
                    "limitOperationSpeed", null,
                    tr("philiatools.hud.lpc.tool.tiling"), tr("philiatools.hud.lpc.tool.tiling")),
            new ToolSpec("lpctools.tools.liquidCleaner.LiquidCleaner", "LCConfig",
                    "limitOperationSpeedConfig", "cleaningBlocks",
                    tr("philiatools.hud.lpc.tool.liquidCleaner"), tr("philiatools.hud.lpc.tool.liquidCleaner")),
            new ToolSpec("lpctools.tools.antiSpawner.AntiSpawner", "ASConfig",
                    "limitOperationSpeedConfig", "placeableItems",
                    tr("philiatools.hud.lpc.tool.antiSpawner"), tr("philiatools.hud.lpc.tool.antiSpawnerShort")),
            new ToolSpec("lpctools.tools.spawnProofer.SpawnProofer", "ASConfig",
                    "limitOperationSpeedConfig", "placeableItems",
                    tr("philiatools.hud.lpc.tool.antiSpawner"), tr("philiatools.hud.lpc.tool.antiSpawnerShort"))
    };

    public static void tick()
    {
        // 功能关闭时完全不启动:不采集、不反射、只保留空闲快照。
        if (!Configs.Features.LPC_TOOLS_GUI.getBooleanValue())
        {
            if (snapshot != Snapshot.IDLE)
            {
                snapshot = Snapshot.IDLE;
            }
            return;
        }

        // 状态按游戏刻实时刷新,与打印机 HUD 的刷新节奏一致。
        snapshot = capture();
    }

    public static Snapshot getSnapshot()
    {
        return snapshot;
    }

    private static Snapshot capture()
    {
        if (!FabricLoader.getInstance().isModLoaded("lpctools"))
        {
            return Snapshot.IDLE;
        }

        List<String> names = new ArrayList<>();
        String shortName = tr("philiatools.hud.lpc.idle");
        double speed = 0.0;
        boolean missing = false;

        for (ToolSpec tool : TOOLS)
        {
            Object config = staticField(tool.className(), tool.configField());

            if (config == null || !booleanValue(config))
            {
                continue;
            }

            names.add(tool.name());

            if (names.size() == 1)
            {
                shortName = tool.shortName();
                speed = operationSpeed(tool);
                missing = !hasMaterial(tool);
            }
        }

        boolean active = !names.isEmpty();
        long tick = 0L;
        Minecraft mc = Minecraft.getInstance();

        if (mc.level != null)
        {
            tick = mc.level.getGameTime();
        }

        boolean waiting = active && LpcQuickShulkerBridge.isPending();

        return new Snapshot(true, active, String.join(" + ", names), shortName,
                tick, active && missing && !waiting, waiting, speed);
    }

    private static Object staticField(String className, String fieldName)
    {
        if (className == null || fieldName == null)
        {
            return null;
        }

        try
        {
            Class<?> type = Class.forName(className);
            Field field = type.getField(fieldName);
            return field.get(null);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static Object field(Object target, String fieldName)
    {
        if (target == null || fieldName == null)
        {
            return null;
        }

        try
        {
            Field field = target.getClass().getField(fieldName);
            return field.get(target);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static boolean booleanValue(Object target)
    {
        Boolean value = (Boolean) invoke(target, "getBooleanValue");
        return value != null && value;
    }

    private static double operationSpeed(ToolSpec tool)
    {
        Object limitConfig = staticField(tool.className(), tool.speedField());
        Object maxSpeed = field(limitConfig, "maxOperationSpeed");
        Double value = (Double) invoke(maxSpeed, "getAsDouble");
        return value == null ? 0.0 : value;
    }

    private static Object invoke(Object target, String methodName, Object... args)
    {
        if (target == null)
        {
            return null;
        }

        Class<?>[] params = new Class<?>[args.length];

        for (int i = 0; i < args.length; i++)
        {
            params[i] = args[i] == null ? Object.class : args[i].getClass();
        }

        try
        {
            Method method = target.getClass().getMethod(methodName, params);
            return method.invoke(target, args);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    /**
     * Ask LPCTools' own restock search whether any configured material is still
     * available. This keeps the "缺材料" state consistent with the tool's own
     * stop condition instead of guessing from a raw inventory count.
     */
    private static boolean hasMaterial(ToolSpec tool)
    {
        if (tool.materialField() == null)
        {
            return true;
        }

        Object listConfig = staticField(tool.className(), tool.materialField());
        Object blockItems = invoke(listConfig, "getBlockItems");

        if (!(blockItems instanceof Iterable<?> items))
        {
            return true;
        }

        Set<Item> allowed = new HashSet<>();

        for (Object item : items)
        {
            if (item instanceof Item value)
            {
                allowed.add(value);
            }
        }

        if (allowed.isEmpty())
        {
            return true;
        }

        try
        {
            Class<?> handRestock = Class.forName(HAND_RESTOCK);
            Method search = null;

            for (Method method : handRestock.getDeclaredMethods())
            {
                if (method.getName().equals("search") && method.getParameterCount() == 2)
                {
                    search = method;
                    break;
                }
            }

            if (search == null)
            {
                return true;
            }

            Object test = createRestockTest(search.getParameterTypes()[0], allowed);
            // HUD 只是只读探测。search 的 mixin 会在找不到材料时自动开盒,
            // 必须在这里屏蔽,否则开出来的盒子没人取料、会话空挂到超时。
            LpcQuickShulkerBridge.setHudProbing(true);
            try
            {
                Object result = search.invoke(null, test, 0);
                return result instanceof Integer slot && slot >= 0;
            }
            finally
            {
                LpcQuickShulkerBridge.setHudProbing(false);
            }
        }
        catch (Throwable ignored)
        {
            return true;
        }
    }

    private static Object createRestockTest(Class<?> testType, Set<Item> allowed)
    {
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getName().equals("isStackOk") && args != null && args.length == 1
                    && args[0] instanceof ItemStack stack)
            {
                return allowed.contains(stack.getItem());
            }
            if (method.getName().equals("test") && args != null && args.length == 1
                    && args[0] instanceof ItemStack stack)
            {
                return allowed.contains(stack.getItem());
            }
            if (method.getName().equals("toString"))
            {
                return "PhiliaToolsLpcMaterialTest";
            }
            if (method.getName().equals("hashCode"))
            {
                return System.identityHashCode(proxy);
            }
            if (method.getName().equals("equals"))
            {
                return proxy == args[0];
            }
            return null;
        };

        if (testType.isAssignableFrom(java.util.function.Predicate.class))
        {
            return Proxy.newProxyInstance(LpcHudBridge.class.getClassLoader(),
                    new Class<?>[] { java.util.function.Predicate.class }, handler);
        }

        try
        {
            Class<?> legacy = Class.forName(RESTOCK_TEST);
            return Proxy.newProxyInstance(LpcHudBridge.class.getClassLoader(),
                    new Class<?>[] { legacy }, handler);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }
}
