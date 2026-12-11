package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.KeyEvent;
import com.neonclient.event.events.MouseButtonEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.util.ChatUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

/**
 * Copies your current coordinates (or the block you are looking at) to the system clipboard
 * when the configured {@code SnapKey} is pressed.
 */
public class CoordSnapperModule extends Module {
    public enum Format {
        SPACED,
        COMMAS,
        LABELED
    }

    private final KeybindSetting snapKey = addSetting(
            new KeybindSetting("SnapKey", "Keybind to copy coordinates to clipboard")
    );
    private final EnumSetting<Format> format = addSetting(
            new EnumSetting<>("Format", "Coordinate formatting style", Format.SPACED)
    );
    private final BooleanSetting useLookedBlock = addSetting(
            new BooleanSetting("TargetBlock", "Copy looked-at block coordinates if within reach", true)
    );

    public CoordSnapperModule() {
        super("CoordSnapper", "Copies your or targeted block coordinates to clipboard via keybind", Category.WIND);
    }

    @EventHandler
    private void onKey(KeyEvent event) {
        if (event.getAction() == GLFW.GLFW_PRESS && event.getKey() != GLFW.GLFW_KEY_UNKNOWN) {
            tryCopy(KeybindSetting.InputType.KEYBOARD, event.getKey());
        }
    }

    @EventHandler
    private void onMouse(MouseButtonEvent event) {
        if (event.getAction() == GLFW.GLFW_PRESS) {
            tryCopy(KeybindSetting.InputType.MOUSE, event.getButton());
        }
    }

    private void tryCopy(KeybindSetting.InputType type, int code) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }
        KeybindSetting.Keybind bind = snapKey.get();
        if (!bind.isBound() || bind.inputType() != type || bind.code() != code) {
            return;
        }

        BlockPos pos = mc.player.getBlockPos();
        if (useLookedBlock.get() && mc.crosshairTarget != null
                && mc.crosshairTarget.getType() == HitResult.Type.BLOCK
                && mc.crosshairTarget instanceof BlockHitResult bhr) {
            pos = bhr.getBlockPos();
        }

        String text = switch (format.get()) {
            case SPACED -> pos.getX() + " " + pos.getY() + " " + pos.getZ();
            case COMMAS -> pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
            case LABELED -> "X: " + pos.getX() + " Y: " + pos.getY() + " Z: " + pos.getZ();
        };

        mc.keyboard.setClipboard(text);
        ChatUtils.info("Copied coordinates: " + text);
    }
}
