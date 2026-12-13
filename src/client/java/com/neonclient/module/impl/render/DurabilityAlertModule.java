package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Feature #18: Low-durability warning HUD badge, sound alert, and optional chat notification. */
public class DurabilityAlertModule extends Module {
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    public final NumberSetting thresholdPercent = addSetting(
            new NumberSetting("ThresholdPercent", "Warn below this durability %", 15.0, 5.0, 50.0, 1.0)
    );
    public final BooleanSetting checkArmor = addSetting(
            new BooleanSetting("CheckArmor", "Check equipped armor pieces", true)
    );
    public final BooleanSetting checkMainHand = addSetting(
            new BooleanSetting("CheckMainHand", "Check main-hand tool/weapon", true)
    );
    public final BooleanSetting checkOffHand = addSetting(
            new BooleanSetting("CheckOffHand", "Check off-hand item (e.g. shield)", true)
    );
    public final BooleanSetting playSound = addSetting(
            new BooleanSetting("PlaySound", "Play warning chime on low durability", true)
    );
    public final BooleanSetting chatAlert = addSetting(
            new BooleanSetting("ChatAlert", "Print a local chat reminder when items dip low", false)
    );
    public final NumberSetting cooldownSeconds = addSetting(
            new NumberSetting("CooldownSeconds", "Minimum seconds between sound/chat chimes", 15.0, 3.0, 60.0, 1.0)
    );
    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "HudX", -1.0, -1.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "HudY", -1.0, -1.0, 1080.0, 1.0));

    private final Map<String, Boolean> previouslyWarned = new HashMap<>();
    private long lastAlertMs = 0L;

    public DurabilityAlertModule() {
        super("DurabilityAlert", "Visual HUD + audio alerts when armor or tools drop below durability threshold", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    @Override
    protected void onDisable() {
        previouslyWarned.clear();
        lastAlertMs = 0L;
    }

    public static double computeDurabilityPercent(int damage, int maxDamage) {
        if (maxDamage <= 0) {
            return 100.0;
        }
        int remaining = Math.max(0, maxDamage - Math.max(0, damage));
        return Math.min(100.0, (remaining * 100.0) / maxDamage);
    }

    public static boolean isLowDurability(int damage, int maxDamage, double thresholdPercent) {
        if (maxDamage <= 0) {
            return false;
        }
        return computeDurabilityPercent(damage, maxDamage) <= thresholdPercent;
    }

    public static boolean shouldTriggerAudio(long nowMs, long lastAlertMs, double cooldownSeconds) {
        if (lastAlertMs <= 0L) {
            return true;
        }
        long cooldownMs = (long) (Math.max(1.0, cooldownSeconds) * 1000.0);
        return (nowMs - lastAlertMs) >= cooldownMs;
    }

    private List<LowItem> collectLowItems(MinecraftClient mc) {
        List<LowItem> list = new ArrayList<>();
        if (mc == null || mc.player == null) {
            return list;
        }
        double limit = thresholdPercent.get();
        if (checkArmor.get()) {
            for (EquipmentSlot slot : ARMOR_SLOTS) {
                addIfLow(list, slot.getName(), mc.player.getEquippedStack(slot), limit);
            }
        }
        if (checkMainHand.get()) {
            addIfLow(list, "mainhand", mc.player.getMainHandStack(), limit);
        }
        if (checkOffHand.get()) {
            addIfLow(list, "offhand", mc.player.getOffHandStack(), limit);
        }
        return list;
    }

    private static void addIfLow(List<LowItem> out, String slotKey, ItemStack stack, double limit) {
        if (stack == null || stack.isEmpty() || !stack.isDamageable()) {
            return;
        }
        int max = stack.getMaxDamage();
        int dmg = stack.getDamage();
        if (isLowDurability(dmg, max, limit)) {
            out.add(new LowItem(slotKey, stack.getName().getString(), computeDurabilityPercent(dmg, max)));
        }
    }

    public boolean hasLowItems(MinecraftClient mc) {
        return !collectLowItems(mc).isEmpty();
    }

    @EventHandler
    private void onTick(InGameTickEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.player.isCreative() || mc.player.isSpectator()) {
            return;
        }
        List<LowItem> low = collectLowItems(mc);
        Map<String, LowItem> activeMap = new HashMap<>();
        for (LowItem item : low) {
            activeMap.put(item.slotKey(), item);
        }

        boolean newlyCrossed = false;
        LowItem firstNew = null;
        for (LowItem item : low) {
            if (!Boolean.TRUE.equals(previouslyWarned.get(item.slotKey()))) {
                newlyCrossed = true;
                if (firstNew == null) {
                    firstNew = item;
                }
            }
            previouslyWarned.put(item.slotKey(), true);
        }
        previouslyWarned.keySet().removeIf(k -> !activeMap.containsKey(k));

        if (newlyCrossed && firstNew != null) {
            long now = System.currentTimeMillis();
            if (shouldTriggerAudio(now, lastAlertMs, cooldownSeconds.get())) {
                lastAlertMs = now;
                if (playSound.get()) {
                    mc.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 0.7f, 0.75f);
                }
                if (chatAlert.get()) {
                    ChatUtils.info(String.format(Locale.ROOT, "Low Durability: %s (%.0f%%)", firstNew.name(), firstNew.percent()));
                }
            }
        }
    }

    public int resolveX(MinecraftClient mc) {
        int saved = hudX.getInt();
        return saved >= 0 ? saved : Math.max(8, (mc.getWindow().getScaledWidth() - getWidgetWidth(mc, true)) / 2);
    }

    public int resolveY(MinecraftClient mc) {
        int saved = hudY.getInt();
        return saved >= 0 ? saved : Math.max(8, mc.getWindow().getScaledHeight() - 78);
    }

    public int getWidgetWidth(MinecraftClient mc, boolean preview) {
        List<String> lines = formatLines(mc, preview);
        int maxW = 112;
        if (mc != null && mc.textRenderer != null) {
            for (String line : lines) {
                maxW = Math.max(maxW, mc.textRenderer.getWidth(line) + 14);
            }
        }
        return maxW;
    }

    public int getWidgetHeight(MinecraftClient mc, boolean preview) {
        return Math.max(20, 8 + formatLines(mc, preview).size() * 11);
    }

    private List<String> formatLines(MinecraftClient mc, boolean preview) {
        List<LowItem> items = collectLowItems(mc);
        List<String> lines = new ArrayList<>();
        if (items.isEmpty()) {
            if (preview) {
                lines.add("! Netherite Chest: 9%");
            }
            return lines;
        }
        for (LowItem item : items) {
            lines.add(String.format(Locale.ROOT, "! %s: %.0f%%", item.name(), item.percent()));
        }
        return lines;
    }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null) {
            return;
        }
        List<String> lines = formatLines(mc, preview);
        if (lines.isEmpty()) {
            return;
        }
        int x = resolveX(mc);
        int y = resolveY(mc);
        int w = getWidgetWidth(mc, preview);
        int h = getWidgetHeight(mc, preview);
        int warnAccent = 0xFFEF4444;
        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, warnAccent, false);

        int ty = y + 4;
        for (String line : lines) {
            ctx.drawTextWithShadow(mc.textRenderer, line, x + 7, ty, 0xFFFEE2E2);
            ty += 11;
        }
    }

    private record LowItem(String slotKey, String name, double percent) {
    }
}
