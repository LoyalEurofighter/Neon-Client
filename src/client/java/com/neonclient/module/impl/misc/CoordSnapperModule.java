/*
 * Derived from Anubis (https://github.com/4ldenz/Anubis-client), Copyright (c) 4ldenz, licensed under GPL-3.0-only.
 * Ported to Neon Client (Yarn mappings, Neon settings) and modified. See THIRD_PARTY_NOTICES.md.
 */
package com.neonclient.module.impl.misc;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

import java.util.Locale;

/** Bind it to a key: press = copy the coordinates you look at (or stand on) to the clipboard. */
public class CoordSnapperModule extends Module {
    public enum Target { LOOKED_AT, OWN_POSITION }

    public enum Format { XYZ_SPACES, XYZ_COMMAS, TP_COMMAND }

    private final EnumSetting<Target> target = addSetting(
            new EnumSetting<>("Target", "LOOKED_AT = block you aim at | OWN_POSITION = where you stand", Target.LOOKED_AT)
    );
    private final NumberSetting range = addSetting(
            new NumberSetting("Range", "How far to look for the block", 256.0, 16.0, 512.0, 1.0)
    );
    private final BooleanSetting stopAtFluids = addSetting(
            new BooleanSetting("StopAtFluids", "Water / lava count as a block", false)
    );
    private final EnumSetting<Format> format = addSetting(
            new EnumSetting<>("Format", "XYZ_SPACES = 1 2 3 | XYZ_COMMAS = 1, 2, 3 | TP_COMMAND = /tp @s 1 2 3", Format.XYZ_SPACES)
    );
    private final BooleanSetting includeDimension = addSetting(
            new BooleanSetting("IncludeDimension", "TP_COMMAND: add /execute in <dimension>", true)
    );
    private final BooleanSetting confirm = addSetting(
            new BooleanSetting("ChatConfirmation", "Show a chat message when something was copied", true)
    );

    public CoordSnapperModule() {
        super("CoordSnapper", "Bind to a key: copies the coordinates you look at / stand on to the clipboard", Category.WIND);
        setDrawn(false);
        range.visibleWhen(() -> target.get() == Target.LOOKED_AT);
        stopAtFluids.visibleWhen(() -> target.get() == Target.LOOKED_AT);
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = getMc();
        if (mc != null && mc.player != null && mc.world != null && mc.currentScreen == null) {
            snap(mc);
        }
        setEnabled(false);
    }

    private void snap(MinecraftClient mc) {
        BlockPos pos;
        if (target.get() == Target.OWN_POSITION) {
            pos = mc.player.getBlockPos();
        } else {
            HitResult hit = mc.player.raycast(range.get(), 1.0f, stopAtFluids.get());
            if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) {
                ChatUtils.warn("CoordSnapper: no loaded block within " + range.getInt() + " blocks of your aim");
                return;
            }
            pos = block.getBlockPos();
            if (format.get() == Format.TP_COMMAND) {
                pos = pos.up();
            }
        }
        String text = switch (format.get()) {
            case XYZ_COMMAS -> String.format(Locale.ROOT, "%d, %d, %d", pos.getX(), pos.getY(), pos.getZ());
            case TP_COMMAND -> includeDimension.get()
                    ? String.format(Locale.ROOT, "/execute in %s run tp @s %d %d %d",
                            mc.world.getRegistryKey().getValue(), pos.getX(), pos.getY(), pos.getZ())
                    : String.format(Locale.ROOT, "/tp @s %d %d %d", pos.getX(), pos.getY(), pos.getZ());
            default -> String.format(Locale.ROOT, "%d %d %d", pos.getX(), pos.getY(), pos.getZ());
        };
        mc.keyboard.setClipboard(text);
        if (confirm.get()) {
            ChatUtils.success("Copied " + text);
        }
    }
}
