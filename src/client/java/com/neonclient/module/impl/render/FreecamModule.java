package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;

/**
 * Tier 1 Render module: detaches the camera from the player entity cleanly so you
 * can fly around builds and observe your own player/anticheat behavior.
 */
public class FreecamModule extends Module {
    private final NumberSetting speed = addSetting(
            new NumberSetting("Speed", "Camera flight speed (blocks/tick)", 0.8, 0.1, 3.0, 0.1)
    );

    private final BooleanSetting showBody = addSetting(
            new BooleanSetting("Body", "Show your own player model while the camera is detached", true)
    );

    /** Non-null while freecam is running; read by the mixins. */
    public static volatile FreecamModule active;

    private boolean cullBefore;
    private double camX;
    private double camY;
    private double camZ;
    private double prevCamX;
    private double prevCamY;
    private double prevCamZ;
    private float camYaw;
    private float camPitch;

    public FreecamModule() {
        super("Freecam", "Detaches camera from player to freely inspect builds and behavior", Category.RENDER);
        setAutoDisableOnDisconnect(true);
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        camX = prevCamX = mc.player.getX();
        camY = prevCamY = mc.player.getEyeY();
        camZ = prevCamZ = mc.player.getZ();
        camYaw = mc.player.getYaw();
        camPitch = mc.player.getPitch();
        cullBefore = mc.chunkCullingEnabled;
        mc.chunkCullingEnabled = false; // no occlusion culling: the camera may be inside blocks
        active = this;
    }

    @Override
    protected void onDisable() {
        active = null;
        MinecraftClient mc = getMc();
        if (mc != null) {
            mc.chunkCullingEnabled = cullBefore;
        }
    }

    /** Mouse movement steers the camera (called per frame from the mouse mixin). */
    public void turn(double yawDelta, double pitchDelta) {
        camYaw += (float) yawDelta * 0.15f;
        camPitch = MathHelper.clamp(camPitch + (float) pitchDelta * 0.15f, -90.0f, 90.0f);
    }

    public boolean showsBody() {
        return showBody.get();
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        prevCamX = camX;
        prevCamY = camY;
        prevCamZ = camZ;

        if (mc.currentScreen != null) {
            return;
        }

        double forward = 0.0;
        double strafe = 0.0;
        double vertical = 0.0;

        if (mc.options.forwardKey.isPressed()) forward += 1.0;
        if (mc.options.backKey.isPressed()) forward -= 1.0;
        if (mc.options.leftKey.isPressed()) strafe += 1.0;
        if (mc.options.rightKey.isPressed()) strafe -= 1.0;
        if (mc.options.jumpKey.isPressed()) vertical += 1.0;
        if (mc.options.sneakKey.isPressed()) vertical -= 1.0;

        double len = Math.hypot(forward, strafe);
        if (len > 1e-4) {
            forward /= len;
            strafe /= len;
        }

        double spd = speed.get();
        double yawRad = Math.toRadians(camYaw);
        camX += (-Math.sin(yawRad) * forward + Math.cos(yawRad) * strafe) * spd;
        camZ += (Math.cos(yawRad) * forward + Math.sin(yawRad) * strafe) * spd;
        camY += vertical * spd;
    }

    public double getInterpolatedX(float tickDelta) {
        return MathHelper.lerp(tickDelta, prevCamX, camX);
    }

    public double getInterpolatedY(float tickDelta) {
        return MathHelper.lerp(tickDelta, prevCamY, camY);
    }

    public double getInterpolatedZ(float tickDelta) {
        return MathHelper.lerp(tickDelta, prevCamZ, camZ);
    }

    public float getCamYaw() {
        return camYaw;
    }

    public float getCamPitch() {
        return camPitch;
    }
}
