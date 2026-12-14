package com.neonclient.module.impl.combat;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.KeyEvent;
import com.neonclient.event.events.MouseButtonEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;

/**
 * Combat module (#61): executes a timed Wind Charge launch -> configurable tick delay ->
 * Mace hotbar swap combo for smash-attack testing on local anticheat labs.
 */
public class MaceWindChargeComboModule extends Module {
    public enum Stage {
        IDLE,
        WAITING_FOR_MACE_SWAP,
        HOLDING_MACE
    }

    private final KeybindSetting comboKey = addSetting(
            new KeybindSetting("ComboKey", "Keybind to trigger Wind Charge -> Mace combo")
    );
    private final NumberSetting swapDelayTicks = addSetting(
            new NumberSetting("SwapDelayTicks", "Ticks to wait after Wind Charge before swapping to Mace", 3.0, 1.0, 12.0, 1.0)
    );
    private final NumberSetting launchPitch = addSetting(
            new NumberSetting("LaunchPitch", "Downward pitch angle used when firing the Wind Charge", 82.0, 45.0, 90.0, 1.0)
    );
    private final BooleanSetting restoreSlotOnLand = addSetting(
            new BooleanSetting("RestoreSlot", "Restore your previous hotbar slot after landing", true)
    );

    private Stage stage = Stage.IDLE;
    private int ticksRemaining = 0;
    private int previousSlot = -1;
    private float savedPitch = 0f;
    private boolean hasSavedPitch = false;

    public MaceWindChargeComboModule() {
        super("MaceWindChargeCombo", "Timed Wind Charge launch -> delay -> Mace swap combo", Category.COMBAT);
        setAutoDisableOnDisconnect(true);
    }

    @EventHandler
    private void onKey(KeyEvent event) {
        if (event.getAction() != GLFW.GLFW_PRESS || event.getKey() == GLFW.GLFW_KEY_UNKNOWN) {
            return;
        }
        checkComboBind(KeybindSetting.InputType.KEYBOARD, event.getKey());
    }

    @EventHandler
    private void onMouseButton(MouseButtonEvent event) {
        if (event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        checkComboBind(KeybindSetting.InputType.MOUSE, event.getButton());
    }

    private void checkComboBind(KeybindSetting.InputType inputType, int code) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.interactionManager == null || mc.currentScreen != null) {
            return;
        }
        KeybindSetting.Keybind bind = comboKey.get();
        if (!bind.isBound() || bind.inputType() != inputType || bind.code() != code) {
            return;
        }
        triggerCombo(mc);
    }

    private void triggerCombo(MinecraftClient mc) {
        int windSlot = InventoryUtils.findHotbarItem(Items.WIND_CHARGE);
        int maceSlot = InventoryUtils.findHotbarItem(Items.MACE);
        if (windSlot == -1 || maceSlot == -1) {
            return;
        }
        previousSlot = mc.player.getInventory().getSelectedSlot();
        savedPitch = mc.player.getPitch();
        hasSavedPitch = true;

        mc.player.getInventory().setSelectedSlot(windSlot);
        mc.player.setPitch(launchPitch.getFloat());
        mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
        mc.player.swingHand(Hand.MAIN_HAND);

        stage = Stage.WAITING_FOR_MACE_SWAP;
        ticksRemaining = Math.max(1, swapDelayTicks.getInt());
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            resetState();
            return;
        }
        if (stage == Stage.WAITING_FOR_MACE_SWAP) {
            if (hasSavedPitch) {
                mc.player.setPitch(savedPitch);
                hasSavedPitch = false;
            }
            if (ticksRemaining > 0) {
                ticksRemaining--;
            }
            if (ticksRemaining <= 0) {
                int maceSlot = InventoryUtils.findHotbarItem(Items.MACE);
                if (maceSlot != -1) {
                    mc.player.getInventory().setSelectedSlot(maceSlot);
                    stage = Stage.HOLDING_MACE;
                } else {
                    resetState();
                }
            }
        } else if (stage == Stage.HOLDING_MACE) {
            if (mc.player.isOnGround() && mc.player.fallDistance == 0f) {
                if (restoreSlotOnLand.get() && previousSlot >= 0 && previousSlot < 9) {
                    mc.player.getInventory().setSelectedSlot(previousSlot);
                }
                resetState();
            }
        }
    }

    public static Stage nextStageAfterDelay(Stage current, int remainingTicks, boolean hasMace) {
        if (current == Stage.WAITING_FOR_MACE_SWAP && remainingTicks <= 0) {
            return hasMace ? Stage.HOLDING_MACE : Stage.IDLE;
        }
        return current;
    }

    private void resetState() {
        stage = Stage.IDLE;
        ticksRemaining = 0;
        previousSlot = -1;
        hasSavedPitch = false;
    }

    @Override
    protected void onDisable() {
        resetState();
    }

    @Override
    public String getHudSuffix() {
        return swapDelayTicks.getInt() + "t";
    }
}
