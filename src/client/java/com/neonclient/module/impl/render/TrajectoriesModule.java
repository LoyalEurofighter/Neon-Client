package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ProjectionUtils;
import com.neonclient.util.RenderUtils;
import com.neonclient.util.WorldDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.List;

/** Shows where the projectile you are about to throw / shoot will land. */
public class TrajectoriesModule extends Module {
    private final ColorSetting color = addSetting(new ColorSetting("Color", "Path color", 0xFF55FF55));
    private final ColorSetting landingColor = addSetting(new ColorSetting("LandingColor", "Landing marker color", 0xFFFFD34D));
    private final BooleanSetting bows = addSetting(new BooleanSetting("Bows", "Bow and crossbow arrows", true));
    private final BooleanSetting throwables = addSetting(new BooleanSetting("Throwables", "Pearls, snowballs, eggs, potions, wind charges, tridents", true));
    private final BooleanSetting showLanding = addSetting(new BooleanSetting("LandingBox", "Draw a marker where it lands", true));
    private final NumberSetting maxSteps = addSetting(
            new NumberSetting("MaxSteps", "How many ticks of flight to simulate", 120.0, 20.0, 300.0, 10.0)
    );

    public TrajectoriesModule() {
        super("Trajectories", "Shows where your projectiles will land", Category.RENDER);
    }

    /** Launch parameters of a held item: speed, gravity and drag, or null if it is not a projectile. */
    static double[] launchOf(MinecraftClient mc, PlayerEntity player, ItemStack stack, boolean allowBows, boolean allowThrowables) {
        Item item = stack.getItem();
        if (allowBows && item == Items.BOW) {
            if (!player.isUsingItem()) {
                return null;
            }
            float pull = Math.min(1.0f, player.getItemUseTime() / 20.0f);
            pull = (pull * pull + pull * 2.0f) / 3.0f;
            return pull < 0.1f ? null : new double[]{pull * 3.0, 0.05, 0.99};
        }
        if (allowBows && item == Items.CROSSBOW) {
            return net.minecraft.item.CrossbowItem.isCharged(stack) ? new double[]{3.15, 0.05, 0.99} : null;
        }
        if (!allowThrowables) {
            return null;
        }
        if (item == Items.ENDER_PEARL || item == Items.SNOWBALL || item == Items.EGG || item == Items.EXPERIENCE_BOTTLE) {
            return new double[]{item == Items.EXPERIENCE_BOTTLE ? 0.7 : 1.5, 0.03, 0.99};
        }
        if (item == Items.SPLASH_POTION || item == Items.LINGERING_POTION) {
            return new double[]{0.5, 0.05, 0.99};
        }
        if (item == Items.WIND_CHARGE) {
            return new double[]{1.5, 0.0, 1.0};
        }
        if (item == Items.TRIDENT) {
            return player.isUsingItem() ? new double[]{2.5, 0.05, 0.99} : null;
        }
        return null;
    }

    /** Simulates the flight; returns the path points (first = start). */
    static List<Vec3d> simulate(MinecraftClient mc, Vec3d start, Vec3d velocity, double gravity, double drag, int steps, HitResult[] hitOut) {
        List<Vec3d> path = new ArrayList<>();
        Vec3d pos = start;
        Vec3d vel = velocity;
        path.add(pos);
        for (int i = 0; i < steps; i++) {
            Vec3d next = pos.add(vel);
            HitResult hit = mc.world.raycast(new RaycastContext(pos, next, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, mc.player));
            if (hit.getType() != HitResult.Type.MISS) {
                path.add(hit.getPos());
                if (hitOut != null) {
                    hitOut[0] = hit;
                }
                return path;
            }
            pos = next;
            path.add(pos);
            boolean water = mc.world.getFluidState(net.minecraft.util.math.BlockPos.ofFloored(pos)).isIn(net.minecraft.registry.tag.FluidTags.WATER);
            double d = water ? 0.8 : drag;
            vel = vel.multiply(d).subtract(0.0, gravity, 0.0);
            if (pos.y < mc.world.getBottomY() - 16) {
                break;
            }
        }
        return path;
    }

    static void drawPath(DrawContext ctx, MinecraftClient mc, List<Vec3d> path, int color, int landing, boolean box, boolean hit) {
        int w = WorldDraw.width(mc);
        int h = WorldDraw.height(mc);
        for (int i = 0; i + 1 < path.size(); i++) {
            Vec3d a = path.get(i);
            Vec3d b = path.get(i + 1);
            float[] seg = ProjectionUtils.projectSegment(a.x, a.y, a.z, b.x, b.y, b.z, w, h);
            if (seg != null) {
                RenderUtils.drawLine(ctx, seg[0], seg[1], seg[2], seg[3], color);
            }
        }
        if (box && hit && !path.isEmpty()) {
            Vec3d e = path.get(path.size() - 1);
            WorldDraw.box(ctx, mc, new Box(e.x - 0.25, e.y - 0.25, e.z - 0.25, e.x + 0.25, e.y + 0.25, e.z + 0.25), landing);
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        PlayerEntity player = mc.player;
        ItemStack stack = null;
        double[] launch = null;
        for (Hand hand : Hand.values()) {
            ItemStack s = player.getStackInHand(hand);
            double[] l = launchOf(mc, player, s, bows.get(), throwables.get());
            if (l != null) {
                stack = s;
                launch = l;
                break;
            }
        }
        if (launch == null) {
            return;
        }
        float delta = event.getTickCounter().getTickProgress(true);
        float yaw = player.getYaw(delta);
        float pitch = player.getPitch(delta);
        Vec3d look = Vec3d.fromPolar(pitch, yaw);
        Vec3d eye = player.getCameraPosVec(delta);
        double yawRad = Math.toRadians(yaw);
        Vec3d start = eye.add(-Math.cos(yawRad) * 0.16, -0.1, -Math.sin(yawRad) * 0.16);
        Vec3d vel = look.multiply(launch[0]);
        // a thrown item inherits your horizontal motion
        Vec3d motion = player.getVelocity();
        vel = vel.add(motion.x, player.isOnGround() ? 0.0 : motion.y, motion.z);
        HitResult[] hit = new HitResult[1];
        List<Vec3d> path = simulate(mc, start, vel, launch[1], launch[2], maxSteps.getInt(), hit);
        drawPath(event.getContext(), mc, path, color.get(), landingColor.get(), showLanding.get(), hit[0] != null);
    }
}
