package com.neonclient.module.impl.render;

import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/** Predicts where a held pearl lands and previews the flight of pearls that are already thrown. */
public class PearlTrajectoryModule extends Module {
    private final BooleanSetting held = addSetting(new BooleanSetting("Held", "Preview the pearl you are holding", true));
    private final BooleanSetting thrown = addSetting(new BooleanSetting("Thrown", "Preview where thrown pearls land", true));
    private final BooleanSetting othersOnly = addSetting(new BooleanSetting("ShowOthers", "Include pearls thrown by other players", true));
    private final ColorSetting heldColor = addSetting(new ColorSetting("HeldColor", "Held pearl path color", 0xFF55FFFF));
    private final ColorSetting thrownColor = addSetting(new ColorSetting("ThrownColor", "Thrown pearl path color", 0xFFAA55FF));
    private final ColorSetting landingColor = addSetting(new ColorSetting("LandingColor", "Landing marker color", 0xFFFFD34D));
    private final BooleanSetting labels = addSetting(new BooleanSetting("Labels", "Show the distance at the landing spot", true));
    private final NumberSetting maxSteps = addSetting(
            new NumberSetting("MaxSteps", "How many ticks of flight to simulate", 160.0, 40.0, 400.0, 10.0)
    );

    public PearlTrajectoryModule() {
        super("PearlTrajectory", "Predicts where a held pearl lands and previews thrown pearls", Category.RENDER);
    }

    private final List<Object[]> pendingLabels = new java.util.ArrayList<>();

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        pendingLabels.clear();
        float delta = event.getTickDelta();
        if (held.get()) {
            boolean holding = false;
            for (Hand hand : Hand.values()) {
                ItemStack s = mc.player.getStackInHand(hand);
                holding |= s.getItem() == Items.ENDER_PEARL;
            }
            if (holding) {
                float yaw = mc.player.getYaw(delta);
                Vec3d look = Vec3d.fromPolar(mc.player.getPitch(delta), yaw);
                Vec3d eye = mc.player.getCameraPosVec(delta);
                double yawRad = Math.toRadians(yaw);
                Vec3d start = eye.add(-Math.cos(yawRad) * 0.16, -0.1, -Math.sin(yawRad) * 0.16);
                Vec3d motion = mc.player.getVelocity();
                Vec3d vel = look.multiply(1.5).add(motion.x, mc.player.isOnGround() ? 0.0 : motion.y, motion.z);
                draw(mc, start, vel, heldColor.get(), delta);
            }
        }
        if (thrown.get()) {
            List<Entity> entities = mc.world.getOtherEntities(null, mc.player.getBoundingBox().expand(160.0), e -> e instanceof EnderPearlEntity);
            for (Entity e : entities) {
                EnderPearlEntity pearl = (EnderPearlEntity) e;
                if (!othersOnly.get() && pearl.getOwner() != mc.player) {
                    continue;
                }
                draw(mc, pearl.getLerpedPos(delta), pearl.getVelocity(), thrownColor.get(), delta);
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || pendingLabels.isEmpty()) {
            return;
        }
        for (Object[] l : pendingLabels) {
            Vec3d p = (Vec3d) l[0];
            WorldDraw.label(event.getContext(), mc, p.x, p.y, p.z, (String) l[1], (Integer) l[2]);
        }
    }

    private void draw(MinecraftClient mc, Vec3d start, Vec3d vel, int color, float delta) {
        HitResult[] hit = new HitResult[1];
        List<Vec3d> path = TrajectoriesModule.simulate(mc, start, vel, 0.03, 0.99, maxSteps.getInt(), hit);
        TrajectoriesModule.drawPath(path, color, landingColor.get(), true, hit[0] != null);
        if (labels.get() && hit[0] != null && !path.isEmpty()) {
            Vec3d end = path.get(path.size() - 1);
            pendingLabels.add(new Object[]{end.add(0.0, 0.5, 0.0),
                    String.format("%.0fm", mc.player.getLerpedPos(delta).distanceTo(end)), landingColor.get()});
        }
    }
}
