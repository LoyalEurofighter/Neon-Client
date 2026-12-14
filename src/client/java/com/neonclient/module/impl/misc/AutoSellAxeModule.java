package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;

/** Switches to a netherite axe in the hotbar and holds left click (for axe sell farms). */
public class AutoSellAxeModule extends Module {
    public AutoSellAxeModule() {
        super("AutoSellAxe", "Holds left click with a netherite axe from your hotbar", Category.WIND);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.options == null) return;
        if (mc.player == null || mc.world == null || mc.currentScreen != null) {
            mc.options.attackKey.setPressed(false);
            return;
        }
        if (!mc.player.getMainHandStack().isOf(Items.NETHERITE_AXE)) {
            int slot = -1;
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getStack(i).isOf(Items.NETHERITE_AXE)) {
                    slot = i;
                    break;
                }
            }
            if (slot < 0) {
                mc.options.attackKey.setPressed(false);
                return;
            }
            mc.player.getInventory().setSelectedSlot(slot);
            mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(slot));
        }
        mc.options.attackKey.setPressed(true);
    }

    @Override
    protected void onDisable() {
        MinecraftClient mc = getMc();
        if (mc != null && mc.options != null) mc.options.attackKey.setPressed(false);
    }
}
