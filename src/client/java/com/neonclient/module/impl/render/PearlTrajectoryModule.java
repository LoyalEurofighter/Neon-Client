package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import com.neonclient.util.WorldDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.AbstractWindChargeEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Predicts where held/thrown Ender Pearls and incoming Wind Charges land, with proximity
 * landing alerts (visual ring, HUD warning banner, and optional audio ping).
 */
public class PearlTrajectoryModule extends Module {
    private final BooleanSetting held = addSetting(new BooleanSetting("Held", "Preview the pearl you are holding", true));
    private final BooleanSetting thrown = addSetting(new BooleanSetting("Thrown", "Preview where thrown pearls land", true));
    private final BooleanSetting windCharges = addSetting(new BooleanSetting("WindCharges", "Also track incoming Wind Charges", true));
    private final BooleanSetting othersOnly = addSetting(new BooleanSetting("ShowOthers", "Include pearls/wind charges thrown by other players", true));
    private final BooleanSetting landingAlert = addSetting(new BooleanSetting("LandingAlert", "Alert when an incoming pearl or wind charge will land near you", true));
    private final NumberSetting alertRadius = addSetting(new NumberSetting("AlertRadius", "Distance in blocks to trigger incoming landing alert", 12.0, 3.0, 32.0, 1.0));
    private final BooleanSetting alertSound = addSetting(new BooleanSetting("AlertSound", "Play a ping sound when an incoming projectile is detected", true));
    private final ColorSetting heldColor = addSetting(new ColorSetting("HeldColor", "Held pearl path color", 0xFF55FFFF));
    private final ColorSetting thrownColor = addSetting(new ColorSetting("ThrownColor", "Thrown pearl path color", 0xFFAA55FF));
    private final ColorSetting windColor = addSetting(new ColorSetting("WindColor", "Incoming Wind Charge path color", 0xFF38BDF8));
    private final ColorSetting landingColor = addSetting(new ColorSetting("LandingColor", "Landing marker color", 0xFFFFD34D));
    private final BooleanSetting labels = addSetting(new BooleanSetting("Labels", "Show the distance at the landing spot", true));
    private final NumberSetting maxSteps = addSetting(
            new NumberSetting("MaxSteps", "How many ticks of flight to simulate", 160.0, 40.0, 400.0, 10.0)
    );

    private final List<Object[]> pendingLabels = new ArrayList<>();
    private final Set<Integer> alertedEntityIds = new HashSet<>();
    private String activeAlertText = "";
    private long alertUntilMs = 0L;

    public PearlTrajectoryModule() {
        super("PearlTrajectory", "Predicts pearl & wind charge landings with incoming proximity alerts", Category.RENDER);
        alertRadius.visibleWhen(landingAlert::get);
        alertSound.visibleWhen(landingAlert::get);
    }

    @Override
    protected void onDisable() {
        pendingLabels.clear();
        alertedEntityIds.clear();
        activeAlertText = "";
        alertUntilMs = 0L;
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        pendingLabels.clear();
        float delta = event.getTickDelta();
        Vec3d playerPos = mc.player.getLerpedPos(delta);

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
                draw(mc, start, vel, 0.03, 0.99, heldColor.get(), delta, null, false);
            }
        }

        if (thrown.get() || windCharges.get()) {
            List<Entity> entities = mc.world.getOtherEntities(
                    null,
                    mc.player.getBoundingBox().expand(160.0),
                    e -> (thrown.get() && e instanceof EnderPearlEntity)
                            || (windCharges.get() && e instanceof AbstractWindChargeEntity)
            );
            for (Entity e : entities) {
                boolean isPearl = e instanceof EnderPearlEntity;
                Entity owner = isPearl
                        ? ((EnderPearlEntity) e).getOwner()
                        : ((AbstractWindChargeEntity) e).getOwner();
                // Multiplayer servers often leave owner null on client; treat null as "other"
                boolean isMine = owner != null && owner == mc.player;
                if (!othersOnly.get() && !isMine) {
                    continue;
                }
                double gravity = isPearl ? 0.03 : 0.0;
                double drag = isPearl ? 0.99 : 0.95;
                int col = isPearl ? thrownColor.get() : windColor.get();
                boolean checkAlert = landingAlert.get() && !isMine;
                draw(mc, e.getLerpedPos(delta), e.getVelocity(), gravity, drag, col, delta, e, checkAlert);
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null) {
            return;
        }
        DrawContext ctx = event.getContext();
        for (Object[] l : pendingLabels) {
            Vec3d p = (Vec3d) l[0];
            WorldDraw.label(ctx, mc, p.x, p.y, p.z, (String) l[1], (Integer) l[2]);
        }
        if (landingAlert.get() && System.currentTimeMillis() < alertUntilMs && !activeAlertText.isEmpty()) {
            int tw = mc.textRenderer.getWidth(activeAlertText);
            int w = tw + 16;
            int x = (mc.getWindow().getScaledWidth() - w) / 2;
            int y = 42;
            RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, 16, 0xFFFF3344, false);
            ctx.drawTextWithShadow(mc.textRenderer, activeAlertText, x + 8, y + 4, 0xFFFFD34D);
        }
    }

    private void draw(
            MinecraftClient mc,
            Vec3d start,
            Vec3d vel,
            double gravity,
            double drag,
            int color,
            float delta,
            Entity entity,
            boolean checkAlert
    ) {
        HitResult[] hit = new HitResult[1];
        List<Vec3d> path = TrajectoriesModule.simulate(mc, start, vel, gravity, drag, maxSteps.getInt(), hit);
        TrajectoriesModule.drawPath(path, color, landingColor.get(), true, hit[0] != null);
        if (hit[0] != null && !path.isEmpty()) {
            Vec3d end = path.get(path.size() - 1);
            double dist = mc.player.getLerpedPos(delta).distanceTo(end);
            if (labels.get()) {
                pendingLabels.add(new Object[]{end.add(0.0, 0.5, 0.0),
                        String.format(Locale.ROOT, "%.0fm", dist), landingColor.get()});
            }
            if (checkAlert && entity != null && dist <= alertRadius.get()) {
                String kind = entity instanceof EnderPearlEntity ? "INCOMING PEARL" : "INCOMING WIND CHARGE";
                activeAlertText = String.format(Locale.ROOT, "%s (%.1fm)", kind, dist);
                alertUntilMs = System.currentTimeMillis() + 1500L;
                if (alertSound.get() && alertedEntityIds.add(entity.getId())) {
                    mc.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 0.5f, 1.8f);
                }
            }
        }
    }
}
