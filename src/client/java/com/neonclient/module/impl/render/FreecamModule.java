package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.ChunkPos;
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

    private final BooleanSetting keepWalking = addSetting(
            new BooleanSetting("KeepWalking", "Your real player keeps walking in the direction you were moving when you turned freecam on", true)
    );
    private final BooleanSetting scrollSpeed = addSetting(
            new BooleanSetting("ScrollSpeed", "Mouse wheel changes the camera speed while freecam is on", true)
    );
    private final NumberSetting chunks = addSetting(
            new NumberSetting("Chunks", "How many chunks around the camera stay loaded on your screen", 12.0, 2.0, 32.0, 1.0)
    );

    /** Walk keys captured when freecam was switched on (forward, back, left, right, jump, sneak, sprint). */
    private boolean[] walk = new boolean[7];
    private float scrolled = 1.0f;
    private ChunkPos focus;
    private int radius = -1;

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
        walk = new boolean[]{
                mc.options.forwardKey.isPressed(), mc.options.backKey.isPressed(),
                mc.options.leftKey.isPressed(), mc.options.rightKey.isPressed(),
                mc.options.jumpKey.isPressed(), mc.options.sneakKey.isPressed(),
                mc.options.sprintKey.isPressed()
        };
        scrolled = 1.0f;
        focus = null;
        radius = -1;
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
            releaseChunks(mc);
        }
    }

    /** Mouse movement steers the camera (called per frame from the mouse mixin). */
    public void turn(double yawDelta, double pitchDelta) {
        camYaw += (float) yawDelta * 0.15f;
        camPitch = MathHelper.clamp(camPitch + (float) pitchDelta * 0.15f, -90.0f, 90.0f);
    }

    /** Mouse wheel: faster / slower camera. Returns true if the scroll was used. */
    public boolean scroll(double amount) {
        if (!scrollSpeed.get() || amount == 0.0) {
            return false;
        }
        float factor = amount > 0.0 ? 1.2f : 1.0f / 1.2f;
        double base = speed.get();
        scrolled = (float) MathHelper.clamp(scrolled * factor, speed.getMin() / base, speed.getMax() * 4.0 / base);
        return true;
    }

    /** Movement the real player keeps doing while the camera is detached (null = stand still). */
    public boolean[] walkState() {
        return keepWalking.get() ? walk : null;
    }

    private void followChunks(MinecraftClient mc) {
        if (mc.world == null || mc.player == null) {
            return;
        }
        ClientWorld world = mc.world;
        ChunkPos camera = new ChunkPos(MathHelper.floor(camX) >> 4, MathHelper.floor(camZ) >> 4);
        ChunkPos feet = mc.player.getChunkPos();
        int span = Math.max(Math.abs(camera.x - feet.x), Math.abs(camera.z - feet.z));
        int preference = MathHelper.clamp(chunks.getInt(), 2, 32);
        ChunkPos next = span > preference
                ? new ChunkPos(feet.x + (camera.x - feet.x) / 2, feet.z + (camera.z - feet.z) / 2)
                : camera;
        int needed = MathHelper.clamp(Math.max(preference, span / 2 + 3), 2, 32);
        if (needed != radius) {
            world.getChunkManager().updateLoadDistance(needed);
            radius = needed;
        }
        if (focus == null || next.x != focus.x || next.z != focus.z) {
            world.getChunkManager().setChunkMapCenter(next.x, next.z);
            focus = next;
            if (mc.worldRenderer != null) {
                mc.worldRenderer.scheduleTerrainUpdate();
            }
        }
    }

    private void releaseChunks(MinecraftClient mc) {
        focus = null;
        radius = -1;
        if (mc.world == null) {
            return;
        }
        if (mc.player != null) {
            ChunkPos feet = mc.player.getChunkPos();
            mc.world.getChunkManager().setChunkMapCenter(feet.x, feet.z);
        }
        mc.world.getChunkManager().updateLoadDistance(mc.options.getClampedViewDistance());
        if (mc.worldRenderer != null) {
            mc.worldRenderer.scheduleTerrainUpdate();
        }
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

        double spd = speed.get() * scrolled;
        double yawRad = Math.toRadians(camYaw);
        camX += (-Math.sin(yawRad) * forward + Math.cos(yawRad) * strafe) * spd;
        camZ += (Math.cos(yawRad) * forward + Math.sin(yawRad) * strafe) * spd;
        camY += vertical * spd;
        followChunks(mc);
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
