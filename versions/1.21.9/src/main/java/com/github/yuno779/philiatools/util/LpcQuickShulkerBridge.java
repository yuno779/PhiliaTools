package com.github.yuno779.philiatools.util;

import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Predicate;

import com.github.yuno779.philiatools.PhiliaTools;
import com.github.yuno779.philiatools.config.Configs;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import fi.dy.masa.malilib.util.InventoryUtils;

/**
 * Soft bridge from PhiliaTools to Quick Shulker, used only to feed LPCTools'
 * filling assistant / tiling / liquid cleaner / anti-spawner restock path.
 *
 * <p>Quick Shulker is never referenced at compile time. The API method is
 * resolved lazily by reflection, and all mixins that call this class are
 * skipped by the mixin plugin when either mod is missing.</p>
 */
public final class LpcQuickShulkerBridge
{
    private static final String QUICK_SHULKER_MOD = "quickshulker";
    private static final String LPCTOOLS_MOD = "lpctools";
    private static final String CLIENT_UTIL = "net.kyrptonaught.quickshulker.client.ClientUtil";
    private static final String OPEN_METHOD = "CheckAndSend";

    private static int tickCount;
    private static int pendingUntil;
    private static int pendingMenuId = -1;
    private static int pendingSourceSlot = -1;
    // 盒子在 inventoryMenu 里的槽位。取到空盒时按这个槽位拉黑,避免拿
    // 过期的客户端 NBT 反复打开同一个已空的盒子。
    private static int pendingBoxMenuSlot = -1;
    private static int emptyBoxSlot = -1;
    private static int emptyBoxUntil = -1;
    private static final int EMPTY_BOX_COOLDOWN = 20;
    // 服务端下发容器内容包的时刻。收到内容包后 findSourceSlot 仍找不到料,
    // 才算真正空盒,可以立刻关盒,不必固定等满观察期。
    private static int contentMenuId = -1;
    private static int contentTick = -1;
    private static int lastAttemptTick = Integer.MIN_VALUE;
    private static int swapTick = -1;
    private static int openTick = -1;
    private static int emptyScanTicks;
    private static int swapAttempts;
    private static boolean swapLanded;
    private static Predicate<ItemStack> pendingWanted;
    private static int pendingOffhandPriority;
    private static boolean pending;
    private static boolean closeAfterSwap;
    // 自动打开盒子时抑制其 GUI:菜单仍在(点击照常发),只是不弹界面,
    // 避免每次补料都闪烁、占用键鼠导致无法转向或按快捷键停工具。
    private static boolean suppressNextContainerScreen;
    // HUD 每次刷新会反射调用 HandRestock.search() 来算「缺材料」,那不是真正的
    // 补料请求。必须屏蔽这条旁路,否则会凭空开盒、却没人来取料,会话挂到超时。
    private static boolean hudProbing;
    // 本次 SWAP 的源槽(盒子内)与目标槽(热键栏/副手)。源槽用来可靠确认材料
    // 是否已被取走;目标槽优先选空热键槽,避免把耐久工具换进盒子。
    private static int pendingSwapSource = -1;
    private static int pendingSwapTarget = -1;

    // SWAP 是异步点击:服务器可能拒绝一次 stateId 不匹配的点击(盒子刚打开时
    // 尤其常见)。盒子本身 1gt 即可打开,所以重试间隔也压到 1gt;到手确认
    // (swapLanded)在重试之前执行,材料已到手就不会重复点击。
    private static final int SWAP_RETRY_TICKS = 1;
    private static final int MAX_SWAP_ATTEMPTS = 10;
    // 发出 SWAP 后最多再等这么多刻就必须收尾。不能再让一次取料把整个
    // "打开等待"时长都耗光——那正是 HUD 长时间停在等待补料的原因。
    private static final int SWAP_SETTLE_TICKS = 20;

    // 参考 Hana 打印机:客户端预测不足为据,只认服务端下发的容器包来确认 SWAP。
    // sourceAfter = 目标槽点击前的内容,targetAfter = 源槽点击前的内容(SWAP 交换)。
    private static final ConfirmedSwap confirmedSwap = new ConfirmedSwap();
    private static boolean loggedFirstAttempt;
    private static boolean loggedFirstTake;
    private static boolean loggedFirstScan;
    private static boolean loggedFirstConfirmation;
    private static boolean loggedOpenFailure;

    private static boolean openMethodResolved;
    private static Method openMethod;
    private static Method legacyRestockTestMethod;

    private LpcQuickShulkerBridge()
    {
    }

    /**
     * 只认服务端包的 SWAP 确认(参考 Litematica-Printer-Hana 的
     * ConfirmedInventorySwap)。handleInventoryMouseClick 的客户端预测会立即
     * 改动本地槽,据此判断"材料已取走"会在服务端其实丢弃点击时误判成功,
     * 进而提前关盒、会话拖到超时——表现为 HUD 停在"等待材料/等待补料"。
     */
    private static final class ConfirmedSwap
    {
        private int containerId = -1;
        private int sourceSlot = -1;
        private int targetSlot = -1;
        private ItemStack sourceAfter = ItemStack.EMPTY;
        private ItemStack targetAfter = ItemStack.EMPTY;
        private boolean sourceConfirmed;
        private boolean targetConfirmed;

        void begin(int containerId, int sourceSlot, int targetSlot,
                   ItemStack sourceBefore, ItemStack targetBefore)
        {
            this.containerId = containerId;
            this.sourceSlot = sourceSlot;
            this.targetSlot = targetSlot;
            this.sourceAfter = targetBefore.copy();
            this.targetAfter = sourceBefore.copy();
            this.sourceConfirmed = false;
            this.targetConfirmed = false;
        }

        boolean active()
        {
            return this.containerId >= 0;
        }

        boolean matches(int containerId)
        {
            return this.active() && this.containerId == containerId;
        }

        /** 单槽更新包(containerId 相同即视为同一菜单)。 */
        void observe(int containerId, int slot, ItemStack stack)
        {
            if (!this.matches(containerId))
            {
                return;
            }
            if (slot == this.sourceSlot)
            {
                this.sourceConfirmed = ItemStack.matches(this.sourceAfter, stack);
            }
            if (slot == this.targetSlot)
            {
                this.targetConfirmed = ItemStack.matches(this.targetAfter, stack);
            }
        }

        /** 整容器内容包。 */
        void observe(int containerId, List<ItemStack> items)
        {
            if (!this.matches(containerId) || items == null)
            {
                return;
            }
            if (this.sourceSlot >= 0 && this.sourceSlot < items.size())
            {
                this.sourceConfirmed = ItemStack.matches(this.sourceAfter, items.get(this.sourceSlot));
            }
            if (this.targetSlot >= 0 && this.targetSlot < items.size())
            {
                this.targetConfirmed = ItemStack.matches(this.targetAfter, items.get(this.targetSlot));
            }
        }

        /**
         * 只要任一槽收到服务端下发的"交换后内容"就证明这次 SWAP 真的落地了。
         * 原先把两个槽都设为必须匹配,只要有一个包因时机/计数变化没对上就
         * 一直等不到确认,会话拖到超时 = HUD 卡在"等待补料"。
         */
        boolean confirmed()
        {
            return this.active() && (this.sourceConfirmed || this.targetConfirmed);
        }

        int sourceSlot()
        {
            return this.sourceSlot;
        }

        int targetSlot()
        {
            return this.targetSlot;
        }

        void reset()
        {
            this.containerId = -1;
            this.sourceSlot = -1;
            this.targetSlot = -1;
            this.sourceAfter = ItemStack.EMPTY;
            this.targetAfter = ItemStack.EMPTY;
            this.sourceConfirmed = false;
            this.targetConfirmed = false;
        }
    }

    /** HUD 只读探测期间禁止触发自动开盒。 */
    public static void setHudProbing(boolean value)
    {
        hudProbing = value;
    }

    public static boolean isAvailable()
    {
        return FabricLoader.getInstance().isModLoaded(LPCTOOLS_MOD)
                && FabricLoader.getInstance().isModLoaded(QUICK_SHULKER_MOD);
    }

    public static boolean isEnabled()
    {
        return Configs.Features.LPC_TOOLS_QUICK_SHULKER.getBooleanValue() && isAvailable();
    }

    private static void clearSession()
    {
        pending = false;
        pendingMenuId = -1;
        pendingSourceSlot = -1;
        pendingBoxMenuSlot = -1;
        swapTick = -1;
        openTick = -1;
        emptyScanTicks = 0;
        swapAttempts = 0;
        swapLanded = false;
        pendingWanted = null;
        pendingSwapSource = -1;
        pendingSwapTarget = -1;
        closeAfterSwap = false;
        suppressNextContainerScreen = false;
        confirmedSwap.reset();
    }

    /**
     * 结束会话时确保我们打开的盒子被关闭。卡住的根因之一:原先只有 SWAP 后的
     * 分支关盒,而超时 / 菜单切换分支只清了状态,盒子 GUI 留在屏幕上,LPCTools
     * 的「GUI 打开即停机」保护随即把工具永久停掉——关掉盒子、重开工具都无效。
     */
    private static void endSession(LocalPlayer player)
    {
        if (player != null && player.containerMenu != player.inventoryMenu)
        {
            player.closeContainer();
        }
        clearSession();
    }

    public static void tick()
    {
        tickCount++;

        if (!isEnabled())
        {
            // 关闭功能时必须连服务端容器一起关。以前只 clearSession,盒子菜单
            // 还留在服务端(界面被我们抑制了所以看不见),再点一下就会取东西。
            if (pending)
            {
                endSession(Minecraft.getInstance().player);
            }
            else
            {
                clearSession();
            }
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;

        // 硬超时:无论处于哪个阶段,都必须关掉我们打开的盒子再结束会话。
        // 否则盒子留在屏幕上,LPC 的 GUI guard 会把工具停住且无法自行恢复。
        if (pending && tickCount >= pendingUntil)
        {
            endSession(player);
            return;
        }

        if (pending && pendingMenuId < 0 && player != null && player.containerMenu != player.inventoryMenu)
        {
            pendingMenuId = player.containerMenu.containerId;
        }

        if (!pending || player == null)
        {
            return;
        }

        // 盒子已经打开、但 LPC 那边没走 restock(或它的 predicate 与 search 时
        // 不同)时,由我们自己驱动取料。否则会话会空挂到「打开等待」超时,
        // 表现为 HUD 一直停在等待补料。第 1 刻留给服务端下发容器内容。
        if (swapTick < 0 && player.containerMenu != player.inventoryMenu
                && pendingWanted != null && openTick >= 0 && tickCount - openTick >= 1)
        {
            if (!sendSwapClick(player))
            {
                // 服务端内容包已到(菜单 id 匹配)却仍找不到料 = 真空盒,立刻关盒;
                // 内容包没到时才走观察期兜底(最多 5 刻),避免固定等 5 刻的顿挫。
                boolean contentArrived = player.containerMenu.containerId == contentMenuId
                        && contentTick >= openTick;
                if (contentArrived || ++emptyScanTicks >= 5)
                {
                    // 盒子是空的(客户端 NBT 过期)。关盒并把这个背包槽位拉黑一小段
                    // 时间,否则 LPC 下一刻 search 又会拿旧 NBT 开同一个空盒。
                    if (pendingBoxMenuSlot >= 0)
                    {
                        emptyBoxSlot = pendingBoxMenuSlot;
                        emptyBoxUntil = tickCount + EMPTY_BOX_COOLDOWN;
                    }
                    PhiliaTools.LOGGER.info("[LPC Quick Shulker] opened box has no matching slot, cooling down menu slot {} for {} ticks",
                            pendingBoxMenuSlot, EMPTY_BOX_COOLDOWN);
                    endSession(player);
                }
            }
            else
            {
                emptyScanTicks = 0;
            }
            return;
        }

        if (swapTick < 0)
        {
            return;
        }

        // 混合判据:服务端包更权威,但往返有延迟;客户端按下 SWAP 时
        // containerMenu.clicked() 会立即改动本地槽,用它做快速路径才能保持
        // "干脆"手感。以前只认服务端包时会白等 1-2 个往返,体验上就是每次
        // 补料都卡一下。若这次点击其实被服务端丢弃,endSession 会关盒,
        // 下一轮 search 找不到材料会立刻重新开盒补料,实现自愈。
        boolean localLanded = pendingSwapSource >= 0
                && pendingSwapSource < player.containerMenu.slots.size()
                && pendingWanted != null
                && !pendingWanted.test(player.containerMenu.slots.get(pendingSwapSource).getItem());

        if (confirmedSwap.confirmed() || localLanded)
        {
            if (!loggedFirstConfirmation)
            {
                loggedFirstConfirmation = true;
                PhiliaTools.LOGGER.info("[LPC Quick Shulker] swap landed (serverConfirmed={}, localPredicted={}, sourceMenuSlot={}, targetMenuSlot={})",
                        confirmedSwap.confirmed(), localLanded,
                        confirmedSwap.sourceSlot(), confirmedSwap.targetSlot());
            }
            swapLanded = true;
        }

        if (swapLanded)
        {
            // 至少留 1 tick 让写回/点击包发出去,再关盒结束会话。
            if (tickCount - swapTick >= 1)
            {
                endSession(player);
            }
            return;
        }

        // 两个判据都没成功时的硬上限:不把整段"打开等待"耗完。
        if (swapTick >= 0 && tickCount - swapTick >= SWAP_SETTLE_TICKS)
        {
            endSession(player);
            return;
        }

        // 尚未收到服务端确认,距离上次点击已过 1gt:重发 SWAP。
        // 每次重试都带最新 container stateId,以纠正被丢弃的点击。
        if (swapAttempts < MAX_SWAP_ATTEMPTS && tickCount - swapTick >= SWAP_RETRY_TICKS
                && player.containerMenu != player.inventoryMenu)
        {
            if (sendSwapClick(player))
            {
                PhiliaTools.LOGGER.info("[LPC Quick Shulker] swap not confirmed by server, retrying ({}/{})",
                        swapAttempts, MAX_SWAP_ATTEMPTS);
            }
        }
    }

    /** 服务端单槽更新包到达时调用,用于确认 SWAP 是否真正落地。 */
    public static void onContainerSlot(int containerId, int slot, ItemStack stack)
    {
        confirmedSwap.observe(containerId, slot, stack);
    }

    /** 服务端整容器内容包到达时调用,用于确认 SWAP 是否真正落地。 */
    public static void onContainerContent(int containerId, List<ItemStack> items)
    {
        confirmedSwap.observe(containerId, items);
        contentMenuId = containerId;
        contentTick = tickCount;
    }

    public static boolean isPending()
    {
        if (!pending || !isEnabled())
        {
            clearSession();
            return false;
        }

        LocalPlayer player = Minecraft.getInstance().player;

        if (player == null || player.containerMenu == player.inventoryMenu)
        {
            // Quick Shulker needs a server round-trip before the GUI opens. During
            // that gap the menu is still the inventory; keep the session alive
            // instead of clearing it, otherwise the tool is stopped as "out of
            // stock" before the box ever opens.
            return tickCount < pendingUntil;
        }

        if (pendingMenuId >= 0 && player.containerMenu.containerId != pendingMenuId)
        {
            // A different GUI was opened (usually one the user opened manually).
            clearSession();
            return false;
        }

        return tickCount < pendingUntil;
    }

    /**
     * True only while the currently open container is the Quick Shulker box that
     * PhiliaTools opened automatically. Used by the mixins that relax LPCTools'
     * "GUI opened -> stop the tool" guard: the guard stays intact for every GUI
     * the user opens by hand, and is bypassed only for our own shulker session.
     */
    public static boolean isAutoShulkerGuiOpen()
    {
        if (!pending || !isEnabled())
        {
            return false;
        }

        LocalPlayer player = Minecraft.getInstance().player;

        if (player == null || player.containerMenu == player.inventoryMenu)
        {
            return false;
        }

        // LPC's onEndTick may run before our own tick() on the very first frame
        // the box is open, so capture the menu id here as well.
        if (pendingMenuId < 0)
        {
            pendingMenuId = player.containerMenu.containerId;
        }

        return player.containerMenu.containerId == pendingMenuId && tickCount < pendingUntil;
    }

    /**
     * 是否抑制某个正在被设置的容器 GUI。只吞掉"我们自己打开的那个盒子"的
     * 界面,用户手动打开的 GUI 一律放行。参考 Litematica-Printer-Hana 的
     * MixinContainerScreenGuard:菜单仍在(点击照常发),只是不弹界面,避免闪烁、
     * 让键鼠继续可用。
     *
     * @param containerScreenMenuId 正在 setScreen 的 AbstractContainerScreen 的 menu.containerId
     */
    public static boolean shouldSuppressAutomatedScreen(int containerScreenMenuId)
    {
        if (!pending || !isEnabled() || tickCount >= pendingUntil)
        {
            return false;
        }

        LocalPlayer player = Minecraft.getInstance().player;

        if (player == null || player.containerMenu == player.inventoryMenu)
        {
            return false;
        }

        // 必须是当前打开的容器菜单本身,避免误伤其它屏幕。
        if (containerScreenMenuId != player.containerMenu.containerId)
        {
            return false;
        }

        if (pendingMenuId < 0)
        {
            pendingMenuId = player.containerMenu.containerId;
        }

        if (containerScreenMenuId != pendingMenuId)
        {
            return false;
        }

        suppressNextContainerScreen = true;
        return true;
    }

    /**
     * Adapts both LPCTools 0.5.x IRestockTest and newer Predicate&lt;ItemStack&gt;
     * into one predicate without importing either LPCTools type here.
     */
    /**
     * 「耐久工具保护」开关开启时,剩余耐久低于阈值的工具不允许被 LPC 选中作为
     * 补料目标。作用在 search 阶段:把这些工具从候选里排除,让 LPC 根本"看不到"
     * 它们,而不是等选中后再暂存。只判断有耐久的物品,且与最大耐久无关。
     */
    public static boolean isToolExcludedFromSearch(ItemStack stack)
    {
        if (!Configs.Features.LPC_QUICK_SHULKER_DURABLE_GUARD.getBooleanValue()
                || stack == null || stack.isEmpty() || !stack.isDamageableItem())
        {
            return false;
        }

        int remaining = stack.getMaxDamage() - stack.getDamageValue();
        return remaining < Configs.Features.LPC_QUICK_SHULKER_DURABLE_THRESHOLD.getIntegerValue();
    }

    public static Predicate<ItemStack> asPredicate(Object restockTest)
    {
        if (restockTest instanceof Predicate<?> predicate)
        {
            @SuppressWarnings("unchecked")
            Predicate<ItemStack> typed = (Predicate<ItemStack>) predicate;
            return typed;
        }

        return stack -> testLegacy(restockTest, stack);
    }

    public static boolean testLegacy(Object restockTest, ItemStack stack)
    {
        if (restockTest == null)
        {
            return false;
        }

        try
        {
            // Invoke the interface method, not a method on the lambda implementation class.
            if (legacyRestockTestMethod == null)
            {
                Class<?> type = Class.forName("lpctools.util.HandRestock$IRestockTest");
                legacyRestockTestMethod = type.getMethod("isStackOk", ItemStack.class);
            }

            Object result = legacyRestockTestMethod.invoke(restockTest, stack);
            return result instanceof Boolean value && value;
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    /** Called by the HandRestock.search mixin when LPCTools found nothing. */
    public static void tryOpenFor(Predicate<ItemStack> wanted, int offhandPriority)
    {
        if (!isEnabled() || wanted == null || hudProbing || isPending())
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        MultiPlayerGameMode gameMode = mc.gameMode;

        if (!loggedFirstAttempt)
        {
            loggedFirstAttempt = true;
            PhiliaTools.LOGGER.info("[LPC Quick Shulker] tryOpenFor called: enabled={}, pending={}, player={}, gameMode={}, menuIsInventory={}, carriedEmpty={}",
                    isEnabled(), pending, player != null, gameMode != null,
                    player != null && player.containerMenu == player.inventoryMenu,
                    player != null && player.containerMenu.getCarried().isEmpty());
        }

        if (player == null || gameMode == null || player.containerMenu != player.inventoryMenu
                || !player.containerMenu.getCarried().isEmpty())
        {
            return;
        }

        int cooldown = Math.max(0, Configs.Features.LPC_QUICK_SHULKER_COOLDOWN.getIntegerValue());

        if (lastAttemptTick >= 0 && tickCount - lastAttemptTick < cooldown)
        {
            return;
        }

        // Mirrors Litematica-Printer-Hana: scan inventoryMenu slots from 9 onward,
        // decode the carried box with getStoredItems(-1), and open only a box whose
        // decoded contents contain the requested item. CheckAndSend takes the
        // inventoryMenu slot index, which server-side Util.openItem() resolves to
        // the real inventory slot via menu.slots.get(index).getContainerSlot().
        AbstractContainerMenu inventoryMenu = player.inventoryMenu;
        int size = inventoryMenu.slots.size();
        int sourceSlot = -1;
        int scannedBoxes = 0;
        int matchedBoxes = 0;
        boolean opened = false;

        for (int menuSlot = 9; menuSlot < size; menuSlot++)
        {
            ItemStack stack = inventoryMenu.slots.get(menuSlot).getItem();

            if (stack.isEmpty() || stack.getCount() != 1
                    || !BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().contains("shulker_box"))
            {
                continue;
            }

            scannedBoxes++;

            // 这个盒子刚被判定为空(NBT 还显示有料、实际已空),冷却期内跳过,
            // 免得拿着过期的 NBT 反复开同一个空盒、把会话空挂到超时。
            if (menuSlot == emptyBoxSlot && tickCount < emptyBoxUntil)
            {
                continue;
            }

            List<ItemStack> contents = InventoryUtils.getStoredItems(stack, -1);
            int found = -1;

            for (int i = 0; i < Math.min(27, contents.size()); i++)
            {
                ItemStack inner = contents.get(i);

                if (!inner.isEmpty() && wanted.test(inner))
                {
                    found = i;
                    break;
                }
            }

            if (found < 0)
            {
                continue;
            }

            matchedBoxes++;

            if (!invokeOpen(stack, menuSlot))
            {
                if (!loggedOpenFailure)
                {
                    loggedOpenFailure = true;
                    PhiliaTools.LOGGER.warn("[LPC Quick Shulker] CheckAndSend failed for matching shulker in menu slot {}, contents={}",
                            menuSlot, contents.size());
                }
                continue;
            }

            opened = true;
            sourceSlot = found;
            pendingBoxMenuSlot = menuSlot;
            PhiliaTools.LOGGER.info("[LPC Quick Shulker] opening shulker in inventory menu slot {}", menuSlot);
            lastAttemptTick = tickCount;
            pending = true;
            pendingSourceSlot = found;
            pendingWanted = wanted;
            pendingOffhandPriority = offhandPriority;
            closeAfterSwap = Configs.Features.LPC_QUICK_SHULKER_AUTO_CLOSE.getBooleanValue();
            openTick = tickCount;
            pendingUntil = tickCount
                    + Math.max(20, Configs.Features.LPC_QUICK_SHULKER_TIMEOUT.getIntegerValue());
            break;
        }

        if (!loggedFirstScan)
        {
            loggedFirstScan = true;
            PhiliaTools.LOGGER.info("[LPC Quick Shulker] first inventory scan: slots={}, shulkerBoxes={}, matchingBoxes={}, opened={}, sourceSlot={}",
                    size, scannedBoxes, matchedBoxes, opened, sourceSlot);
        }
    }

    /** Called by the HandRestock.restock mixin while a Quick Shulker menu is open. */
    public static boolean takeFromOpenBox(Predicate<ItemStack> wanted, int offhandPriority)
    {
        if (!isEnabled() || wanted == null)
        {
            return false;
        }

        // 会话期内 SWAP 由 tick() 独占推进。LPC 每个 tick 都会调用 restock,
        // 若这里每次都重新点一次,会把上一次仍在飞行、刚落到手的材料又换回盒子,
        // 导致材料反复进出、永远到不了手。已发起取料后只回报成功,由 tick 重试。
        if (swapTick >= 0)
        {
            return true;
        }

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        MultiPlayerGameMode gameMode = mc.gameMode;

        if (!loggedFirstTake)
        {
            loggedFirstTake = true;
            PhiliaTools.LOGGER.info("[LPC Quick Shulker] takeFromOpenBox called: enabled={}, pending={}, menuIsInventory={}",
                    isEnabled(), pending, player != null && player.containerMenu == player.inventoryMenu);
        }

        if (player == null || gameMode == null || player.containerMenu == player.inventoryMenu)
        {
            return false;
        }

        // Never touch a container the user opened manually.
        if (!isPending())
        {
            return false;
        }

        if (pendingMenuId < 0)
        {
            pendingMenuId = player.containerMenu.containerId;
        }

        // Hana Printer records the first matching source slot while decoding the carried
        // box, then starts the container scan from that slot. findSourceSlot does the same.
        int sourceSlot = findSourceSlot(player, wanted);
        if (sourceSlot < 0)
        {
            return false;
        }

        // 记住本次取料的目标,供 tick() 确认材料是否真的到手以及失败重试。
        // 优先沿用开盒时 search 的 predicate:它才是真正匹配到盒内材料的那个;
        // restock 传进来的 predicate 若不同,会找不到源槽导致空挂。
        if (pendingWanted == null)
        {
            pendingWanted = wanted;
            pendingOffhandPriority = offhandPriority;
        }
        closeAfterSwap = Configs.Features.LPC_QUICK_SHULKER_AUTO_CLOSE.getBooleanValue();

        return sendSwapClick(player, sourceSlot, offhandPriority);
    }

    /** 发送一次 SWAP 点击。sourceSlot 省略时按 pendingWanted 重新扫描盒子。 */
    private static boolean sendSwapClick(LocalPlayer player)
    {
        int sourceSlot = findSourceSlot(player, pendingWanted);
        if (sourceSlot < 0)
        {
            return false;
        }
        return sendSwapClick(player, sourceSlot, pendingOffhandPriority);
    }

    private static boolean sendSwapClick(LocalPlayer player, int sourceSlot, int offhandPriority)
    {
        MultiPlayerGameMode gameMode = Minecraft.getInstance().gameMode;
        if (gameMode == null || player.containerMenu == player.inventoryMenu)
        {
            return false;
        }

        ItemStack sourceStack = player.containerMenu.slots.get(sourceSlot).getItem();
        int button = offhandPriority == -1
                ? Inventory.SLOT_OFFHAND
                : player.getInventory().getSelectedSlot();

        // 「禁止耐久物品入盒」:目标手槽只要有耐久的物品,就不让它被 SWAP 进盒。
        // 做法是把材料改放进一个空热键槽并切到该槽,完全不碰拿工具的手。
        // 这与「耐久工具保护」独立:那个开关作用在 LPC 的搜索阶段(见 mixin),
        // 这里只看目标手槽是否有耐久物品。没有空槽时宁可不取料,也不让耐久物品入盒。
        if (Configs.Features.LPC_QUICK_SHULKER_NO_DURABLE_IN_BOX.getBooleanValue())
        {
            ItemStack held = player.getInventory().getItem(button);
            if (!held.isEmpty() && held.isDamageableItem())
            {
                int spare = findSpareHotbarSlot(player, button, sourceSlot);
                if (spare < 0)
                {
                    return false;
                }
                button = spare;
                player.getInventory().setSelectedSlot(spare);
            }
        }

        // 记录交换前后的内容,供服务端包确认。SWAP 会把源槽变成目标槽原来的
        // 内容,把目标槽变成源槽原来的内容;只有服务端包同时匹配这两者才算落地。
        // handleInventoryMouseClick 的 button 是「背包槽号」(热键栏 0-8 / 副手 40),
        // 而服务端 ContainerSetSlot 包里是「菜单槽号」(例如 27 号盒子菜单中
        // 热键栏 0 = 菜单槽 27)。两者混用会让目标槽永远收不到确认包,
        // 会话只能拖到超时。这里必须先换算成菜单槽号。
        // 副手在很多容器菜单里并不存在对应槽位;映射不到也照常发送点击,
        // 只是放弃用目标槽做确认(源槽确认 + 本地预测足够)。
        int targetMenuSlot = menuSlotOfInventorySlot(player, button);

        ItemStack targetBefore = player.getInventory().getItem(button).copy();
        confirmedSwap.begin(player.containerMenu.containerId, sourceSlot, targetMenuSlot,
                sourceStack, targetBefore);

        PhiliaTools.LOGGER.info("[LPC Quick Shulker] taking {} from menu slot {} into slot {}",
                sourceStack.getItem().getName(sourceStack).getString(), sourceSlot, button);

        gameMode.handleInventoryMouseClick(
                player.containerMenu.containerId, sourceSlot, button, ClickType.SWAP, player);
        pendingSwapSource = sourceSlot;
        pendingSwapTarget = button;
        swapTick = tickCount;
        swapAttempts++;
        return true;
    }

    /** 找一个既能放下工具、又不是盒子自身所在的空热键槽。 */
    private static int findSpareHotbarSlot(LocalPlayer player, int handSlot, int sourceMenuSlot)
    {
        Inventory inv = player.getInventory();
        for (int i = 0; i < 9; i++)
        {
            if (i == handSlot || menuSlotOfInventorySlot(player, i) == sourceMenuSlot)
            {
                continue;
            }
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty())
            {
                return i;
            }
        }
        return -1;
    }

    /** 背包槽号(含副手) -> 当前 containerMenu 里的槽索引。 */
    private static int menuSlotOfInventorySlot(LocalPlayer player, int inventorySlot)
    {
        for (int i = 0; i < player.containerMenu.slots.size(); i++)
        {
            Slot slot = player.containerMenu.slots.get(i);
            if (slot.container == player.getInventory() && slot.getContainerSlot() == inventorySlot)
            {
                return i;
            }
        }
        return -1;
    }

    /** 在已打开的盒子里找一个满足条件的源槽(跳过玩家背包槽)。 */
    private static int findSourceSlot(LocalPlayer player, Predicate<ItemStack> wanted)
    {
        if (wanted == null || player.containerMenu == player.inventoryMenu)
        {
            return -1;
        }

        int containerSlots = Math.min(27, player.containerMenu.slots.size());
        int start = pendingSourceSlot >= 0 && pendingSourceSlot < containerSlots ? pendingSourceSlot : 0;

        for (int offset = 0; offset < containerSlots; offset++)
        {
            int i = (start + offset) % containerSlots;
            Slot slot = player.containerMenu.slots.get(i);
            if (slot.container == player.getInventory())
            {
                continue;
            }
            if (wanted.test(slot.getItem()))
            {
                return i;
            }
        }
        return -1;
    }

    /** Invokes LPCTools' own search without importing either generation's test type. */
    public static int invokeSearch(Object restockTest, int offhandPriority)
    {
        try
        {
            Class<?> handRestock = Class.forName("lpctools.util.HandRestock");

            for (Method method : handRestock.getDeclaredMethods())
            {
                if (!method.getName().equals("search") || method.getParameterCount() != 2)
                {
                    continue;
                }

                Class<?>[] params = method.getParameterTypes();

                if (params[1] != int.class || !params[0].isInstance(restockTest))
                {
                    continue;
                }

                Object result = method.invoke(null, restockTest, offhandPriority);
                return result instanceof Integer value ? value : -1;
            }
        }
        catch (Throwable t)
        {
            return -1;
        }

        return -1;
    }

    private static boolean invokeOpen(ItemStack stack, int menuSlot)
    {
        if (!openMethodResolved)
        {
            openMethodResolved = true;

            try
            {
                openMethod = Class.forName(CLIENT_UTIL).getMethod(OPEN_METHOD, ItemStack.class, int.class);
            }
            catch (Throwable t)
            {
                PhiliaTools.LOGGER.warn("Quick Shulker API incompatible; LPC Tools quick-shulker support disabled", t);
                openMethod = null;
            }
        }

        if (openMethod == null)
        {
            return false;
        }

        try
        {
            Object result = openMethod.invoke(null, stack, menuSlot);
            return result instanceof Boolean value && value;
        }
        catch (Throwable t)
        {
            return false;
        }
    }
}
