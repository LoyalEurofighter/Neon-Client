package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvents;

/** Feature #53: Loud audio chime and pulsing screen-edge flash when equipped Elytra drops below 15 durability. */
public class ElytraDurabilityAlertModule extends Module {
    public final NumberSetting threshold = addSetting(
            new NumberSetting("Threshold", "Warn when Elytra remaining durability is at or below this value", 15.0, 2.0, 60.0, 1.0)
    );
    public final BooleanSetting playSound = addSetting(new BooleanSetting("PlaySound", "Play loud warning alarm sound", true));
    public final BooleanSetting screenFlash = addSetting(new BooleanSetting("ScreenFlash", "Flash red/amber banner and border on screen", true));

    private long lastSoundMs = 0L;

    public ElytraDurabilityAlertModule() {
        super("ElytraDurabilityAlert", "Loud audio and screen flash warning when equipped Elytra is nearly broken", Category.RENDER);
    }

    @Override
    protected void onDisable() {
        lastSoundMs = 0L;
    }

    public static boolean isElytraCritical(int damage, int maxDamage, int threshold) {
        if (maxDamage <= 0) return false;
        int remaining = Math.max(0, maxDamage - damage);
        return remaining <= Math.max(1, threshold);
    }

    private int getRemainingElytraDurability(MinecraftClient mc) {
        if (mc == null || mc.player == null) return -1;
        ItemStack chest = mc.player.getEquippedStack(EquipmentSlot.CHEST);
        if (chest == null || chest.isEmpty() || chest.getItem() != Items.ELYTRA) return -1;
        return Math.max(0, chest.getMaxDamage() - chest.getDamage());
    }

    @EventHandler
    private void onTick(InGameTickEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || !playSound.get()) return;
        ItemStack chest = mc.player.getEquippedStack(EquipmentSlot.CHEST);
        if (chest == null || chest.getItem() != Items.ELYTRA) return;
        if (isElytraCritical(chest.getDamage(), chest.getMaxDamage(), threshold.getInt())) {
            long now = System.currentTimeMillis();
            if (now - lastSoundMs >= 2500L) {
                lastSoundMs = now;
                mc.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 1.0f, 0.55f);
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if (!screenFlash.get()) return;
        MinecraftClient mc = getMc();
        int rem = getRemainingElytraDurability(mc);
        if (rem < 0 || rem > threshold.getInt()) return;

        DrawContext ctx = event.getContext();
        int w = mc.getWindow().getScaledWidth();
        int h = mc.getWindow().getScaledHeight();
        double pulse = 0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 130.0);
        int alpha = (int) Math.round(45 + pulse * 75);
        int borderColor = (alpha << 24) | 0xFF3322;
        ctx.fill(0, 0, w, 6, borderColor);
        ctx.fill(0, h - 6, w, h, borderColor);
        String warn = "⚠ ELYTRA CRITICAL: " + rem + " DURABILITY LEFT!";
        int tw = mc.textRenderer.getWidth(warn);
        ctx.fill((w - tw) / 2 - 6, 18, (w + tw) / 2 + 6, 32, 0xCC180A0E);
        ctx.drawTextWithShadow(mc.textRenderer, warn, (w - tw) / 2, 21, 0xFFFF5555);
    }
}
