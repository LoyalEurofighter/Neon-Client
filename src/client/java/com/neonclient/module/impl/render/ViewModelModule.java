package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.RenderHeldItemEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;

/**
 * Client-only first-person ViewModel / hand tweaks: X/Y/Z offsets, scale, and rotation angles
 * for main hand and offhand (pairs smoothly with {@link com.neonclient.module.impl.misc.SlowSwingModule}).
 */
public class ViewModelModule extends Module {
    private final NumberSetting mainX = addSetting(new NumberSetting("MainX", "Main-hand X offset", 0.0, -1.0, 1.0, 0.02));
    private final NumberSetting mainY = addSetting(new NumberSetting("MainY", "Main-hand Y offset", 0.0, -1.0, 1.0, 0.02));
    private final NumberSetting mainZ = addSetting(new NumberSetting("MainZ", "Main-hand Z offset", 0.0, -1.0, 1.0, 0.02));
    private final NumberSetting mainScale = addSetting(new NumberSetting("MainScale", "Main-hand item scale", 1.0, 0.3, 1.8, 0.05));

    private final BooleanSetting separateOffhand = addSetting(
            new BooleanSetting("SeparateOffhand", "Configure offhand offset & scale independently", false)
    );
    private final NumberSetting offX = addSetting(new NumberSetting("OffX", "Offhand X offset", 0.0, -1.0, 1.0, 0.02));
    private final NumberSetting offY = addSetting(new NumberSetting("OffY", "Offhand Y offset", 0.0, -1.0, 1.0, 0.02));
    private final NumberSetting offZ = addSetting(new NumberSetting("OffZ", "Offhand Z offset", 0.0, -1.0, 1.0, 0.02));
    private final NumberSetting offScale = addSetting(new NumberSetting("OffScale", "Offhand item scale", 1.0, 0.3, 1.8, 0.05));

    private final NumberSetting rotX = addSetting(new NumberSetting("RotX", "Pitch rotation angle (degrees)", 0.0, -90.0, 90.0, 1.0));
    private final NumberSetting rotY = addSetting(new NumberSetting("RotY", "Yaw rotation angle (degrees)", 0.0, -90.0, 90.0, 1.0));
    private final NumberSetting rotZ = addSetting(new NumberSetting("RotZ", "Roll rotation angle (degrees)", 0.0, -90.0, 90.0, 1.0));

    public ViewModelModule() {
        super("ViewModel", "Customizes first-person hand/item position, scale, and rotation", Category.RENDER);
        offX.visibleWhen(separateOffhand::get);
        offY.visibleWhen(separateOffhand::get);
        offZ.visibleWhen(separateOffhand::get);
        offScale.visibleWhen(separateOffhand::get);
    }

    @EventHandler
    private void onRenderHeldItem(RenderHeldItemEvent event) {
        MatrixStack matrices = event.getMatrices();
        boolean isMain = event.getHand() == Hand.MAIN_HAND;
        float tx;
        float ty;
        float tz;
        float sc;
        if (isMain || !separateOffhand.get()) {
            tx = isMain ? mainX.getFloat() : -mainX.getFloat();
            ty = mainY.getFloat();
            tz = mainZ.getFloat();
            sc = mainScale.getFloat();
        } else {
            tx = offX.getFloat();
            ty = offY.getFloat();
            tz = offZ.getFloat();
            sc = offScale.getFloat();
        }

        if (tx != 0.0f || ty != 0.0f || tz != 0.0f) {
            matrices.translate(tx, ty, tz);
        }
        float rx = rotX.getFloat();
        float ry = rotY.getFloat();
        float rz = rotZ.getFloat();
        if (rx != 0.0f) {
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rx));
        }
        if (ry != 0.0f) {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isMain ? ry : -ry));
        }
        if (rz != 0.0f) {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isMain ? rz : -rz));
        }
        if (sc != 1.0f) {
            matrices.scale(sc, sc, sc);
        }
    }
}
