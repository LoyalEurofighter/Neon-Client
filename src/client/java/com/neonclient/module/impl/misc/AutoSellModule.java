package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.setting.StringSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Runs /sell in a loop: opens the sell menu, shift-clicks every inventory stack into it and presses the green
 * confirm button. Ported from the old Gooba client and rewritten for Neon.
 */
public class AutoSellModule extends Module {
    private enum State { IDLE, SEND_COMMAND, WAIT_MENU, FILL, POST_FILL, CLICK_SELL, POST_SELL, COOLDOWN }

    private final StringSetting menuTitle = addSetting(new StringSetting("MenuTitle", "Title of the sell menu", "Sell", 32));
    private final NumberSetting minCycle = addSetting(new NumberSetting("MinCycleDelay", "Min ticks between cycles", 1, 0, 20, 1));
    private final NumberSetting maxCycle = addSetting(new NumberSetting("MaxCycleDelay", "Max ticks between cycles", 3, 0, 20, 1));
    private final NumberSetting menuWait = addSetting(new NumberSetting("MenuOpenWait", "Ticks to wait for the menu", 3, 0, 20, 1));
    private final BooleanSetting randomize = addSetting(new BooleanSetting("RandomizeDelays", "Add +-1 tick of jitter", true));
    private final BooleanSetting messages = addSetting(new BooleanSetting("Messages", "Show chat messages", true));
    private final BooleanSetting background = addSetting(new BooleanSetting("BackgroundMode", "Keep running when the window loses focus", true));

    private State state = State.IDLE;
    private int ticks;
    private int delay = 1;
    private int retries;
    private int cycles;
    private boolean prevPause = true;

    public AutoSellModule() {
        super("AutoSell", "Automatically runs /sell and confirms the sell menu", Category.WIND);
    }

    @Override
    protected void onEnable() {
        state = State.IDLE;
        ticks = 0;
        delay = 1;
        retries = 0;
        cycles = 0;
        MinecraftClient mc = getMc();
        if (mc != null && background.get() && mc.options != null) {
            prevPause = mc.options.pauseOnLostFocus;
            mc.options.pauseOnLostFocus = false;
        }
    }

    @Override
    protected void onDisable() {
        MinecraftClient mc = getMc();
        if (mc != null && background.get() && mc.options != null) {
            mc.options.pauseOnLostFocus = prevPause;
        }
        if (cycles > 0) msg("§cAuto Sell off §7- cycles: §e" + cycles);
        state = State.IDLE;
    }

    private void msg(String s) {
        MinecraftClient mc = getMc();
        if (messages.get() && mc != null && mc.player != null) {
            mc.player.sendMessage(Text.literal("§8[§a$§8] " + s), false);
        }
    }

    private int jitter(int v) {
        return randomize.get() ? Math.max(0, v + ThreadLocalRandom.current().nextInt(-1, 2)) : Math.max(0, v);
    }

    private int cycleDelay() {
        int a = (int) Math.min(minCycle.get(), maxCycle.get());
        int b = (int) Math.max(minCycle.get(), maxCycle.get());
        return jitter(a == b ? a : ThreadLocalRandom.current().nextInt(a, b + 1));
    }

    private void go(State s, int wait) {
        state = s;
        ticks = 0;
        delay = wait;
    }

    private GenericContainerScreenHandler menu(MinecraftClient mc) {
        if (mc.currentScreen instanceof GenericContainerScreen g
                && g.getTitle().getString().trim().equalsIgnoreCase(menuTitle.get().trim())) {
            return g.getScreenHandler();
        }
        return null;
    }

    private static boolean isPane(Item i) {
        return i == Items.LIME_STAINED_GLASS_PANE || i == Items.GREEN_STAINED_GLASS_PANE
                || i == Items.GRAY_STAINED_GLASS_PANE || i == Items.BLACK_STAINED_GLASS_PANE
                || i == Items.RED_STAINED_GLASS_PANE;
    }

    private boolean inventoryHasItems(MinecraftClient mc) {
        for (int i = 0; i < 36; i++) {
            if (!mc.player.getInventory().getStack(i).isEmpty()) return true;
        }
        return false;
    }

    private boolean menuHasItems(GenericContainerScreenHandler h) {
        for (int i = 0; i < h.getRows() * 9; i++) {
            Slot s = h.getSlot(i);
            if (s.hasStack() && !isPane(s.getStack().getItem())) return true;
        }
        return false;
    }

    private void closeScreen(MinecraftClient mc) {
        if (mc.currentScreen != null) mc.player.closeHandledScreen();
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.interactionManager == null) return;
        ticks++;
        if (ticks < delay) return;
        GenericContainerScreenHandler h = menu(mc);
        switch (state) {
            case IDLE -> {
                if (h == null) {
                    if (!inventoryHasItems(mc)) {
                        go(State.IDLE, cycleDelay());
                    } else {
                        retries = 0;
                        state = State.SEND_COMMAND;
                    }
                } else if (!inventoryHasItems(mc) && !menuHasItems(h)) {
                    go(State.IDLE, cycleDelay());
                } else {
                    state = State.FILL;
                }
            }
            case SEND_COMMAND -> {
                if (mc.currentScreen != null) {
                    closeScreen(mc);
                    go(State.IDLE, jitter(2));
                } else {
                    mc.player.networkHandler.sendChatCommand("sell");
                    go(State.WAIT_MENU, jitter(menuWait.get().intValue()));
                }
            }
            case WAIT_MENU -> {
                if (h != null) {
                    state = State.FILL;
                } else if (ticks >= delay + 20) {
                    msg("§cMenu did not open, retrying.");
                    go(State.IDLE, jitter(3));
                }
            }
            case FILL -> {
                if (h == null) {
                    go(State.IDLE, jitter(2));
                    return;
                }
                for (int i = h.getRows() * 9; i < h.slots.size(); i++) {
                    Slot s = h.getSlot(i);
                    if (s.hasStack()) {
                        mc.interactionManager.clickSlot(h.syncId, i, 0, SlotActionType.QUICK_MOVE, mc.player);
                    }
                }
                go(State.POST_FILL, jitter(1));
            }
            case POST_FILL -> state = State.CLICK_SELL;
            case CLICK_SELL -> {
                if (h == null) {
                    go(State.IDLE, jitter(2));
                    return;
                }
                int button = -1;
                for (int i = 0; i < h.getRows() * 9; i++) {
                    Slot s = h.getSlot(i);
                    if (s.hasStack() && (s.getStack().getItem() == Items.LIME_STAINED_GLASS_PANE
                            || s.getStack().getItem() == Items.GREEN_STAINED_GLASS_PANE)) {
                        button = i;
                    }
                }
                if (button < 0) {
                    retries++;
                    closeScreen(mc);
                    if (retries > 3) {
                        msg("§cSell button not found after 3 retries.");
                        retries = 0;
                        go(State.COOLDOWN, cycleDelay());
                    } else {
                        go(State.SEND_COMMAND, jitter(3));
                    }
                } else {
                    retries = 0;
                    mc.interactionManager.clickSlot(h.syncId, button, 0, SlotActionType.PICKUP, mc.player);
                    cycles++;
                    msg("§aSold! §7Cycle §e#" + cycles);
                    go(State.POST_SELL, jitter(1));
                }
            }
            case POST_SELL -> {
                if (h != null && (inventoryHasItems(mc) || menuHasItems(h))) {
                    state = State.FILL;
                } else {
                    go(State.IDLE, h != null ? cycleDelay() : jitter(1));
                }
            }
            case COOLDOWN -> go(State.IDLE, cycleDelay());
        }
    }
}
