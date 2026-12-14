package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.KeybindSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import org.lwjgl.glfw.GLFW;

/** Feature #34: Hold a key to orbit the third-person camera 360 degrees around your player without turning. */
public class FreeLookModule extends Module {
    public static FreeLookModule active;

    public final BooleanSetting invertPitch = addSetting(new BooleanSetting("InvertPitch", "Invert vertical orbit pitch", false));
    public final BooleanSetting autoThirdPerson = addSetting(new BooleanSetting("AutoThirdPerson", "Automatically switch to 3rd-person while held", true));

    private float camYaw;
    private float camPitch;
    private Perspective previousPerspective;

    public FreeLookModule() {
        super("FreeLook", "Hold a key to orbit the camera 360 degrees around your character without turning", Category.RENDER);
        setKeybind(KeybindSetting.Keybind.key(GLFW.GLFW_KEY_LEFT_ALT, KeybindSetting.BindMode.HOLD));
        setDrawn(false);
    }

    public static float clampPitch(float pitch) {
        return Math.max(-90.0f, Math.min(90.0f, pitch));
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            setEnabled(false);
            return;
        }
        camYaw = mc.player.getYaw();
        camPitch = mc.player.getPitch();
        previousPerspective = mc.options.getPerspective();
        if (autoThirdPerson.get() && previousPerspective == Perspective.FIRST_PERSON) {
            mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        }
        active = this;
    }

    @Override
    protected void onDisable() {
        active = null;
        MinecraftClient mc = getMc();
        if (mc != null && previousPerspective != null && autoThirdPerson.get()) {
            mc.options.setPerspective(previousPerspective);
        }
        previousPerspective = null;
    }

    @Override
    protected void onDisconnect() {
        active = null;
        previousPerspective = null;
    }

    public void turn(double deltaYaw, double deltaPitch) {
        camYaw += (float) (deltaYaw * 0.15);
        float dp = (float) (deltaPitch * 0.15);
        camPitch = clampPitch(camPitch + (invertPitch.get() ? -dp : dp));
    }

    public float getCamYaw() { return camYaw; }
    public float getCamPitch() { return camPitch; }
}
