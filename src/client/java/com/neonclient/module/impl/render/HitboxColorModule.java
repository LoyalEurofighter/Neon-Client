package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Feature #16: Dynamic entity hitbox renderer colored by combat reach, friend status, and look vectors. */
public class HitboxColorModule extends Module {
    public final NumberSetting reach = addSetting(
            new NumberSetting("Reach", "In-range combat distance threshold (blocks)", 3.0, 1.0, 6.0, 0.1)
    );
    public final ColorSetting inRangeColor = addSetting(
            new ColorSetting("InRangeColor", "Hitbox color when entity is within reach", 0xFF22C55E)
    );
    public final ColorSetting outOfRangeColor = addSetting(
            new ColorSetting("OutOfRangeColor", "Hitbox color when entity is outside reach", 0xFFEF4444)
    );
    public final ColorSetting friendColor = addSetting(
            new ColorSetting("FriendColor", "Hitbox color for players in your friend list", 0xFF38BDF8)
    );
    public final BooleanSetting playersOnly = addSetting(
            new BooleanSetting("PlayersOnly", "Only draw hitboxes for players", false)
    );
    public final BooleanSetting showEyeHeight = addSetting(
            new BooleanSetting("ShowEyeHeight", "Highlight the entity's eye-height ring", true)
    );
    public final ColorSetting eyeColor = addSetting(
            new ColorSetting("EyeColor", "Eye-height indicator color", 0xFFFFFF00)
    );
    public final BooleanSetting showLookLine = addSetting(
            new BooleanSetting("ShowLookLine", "Draw the entity's eye look vector", false)
    );
    public final NumberSetting range = addSetting(
            new NumberSetting("Range", "Maximum render distance (blocks)", 32.0, 4.0, 96.0, 2.0)
    );

    public HitboxColorModule() {
        super("HitboxColor", "Reach-aware custom entity hitboxes with friend tinting and eye/look guides", Category.RENDER);
    }

    /** Shortest Euclidean distance from player's eye position to the entity axis-aligned bounding box. */
    public static double computeEyeDistanceToBox(
            double eyeX, double eyeY, double eyeZ,
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ
    ) {
        double cx = Math.max(minX, Math.min(eyeX, maxX));
        double cy = Math.max(minY, Math.min(eyeY, maxY));
        double cz = Math.max(minZ, Math.min(eyeZ, maxZ));
        double dx = eyeX - cx;
        double dy = eyeY - cy;
        double dz = eyeZ - cz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static int selectHitboxColor(
            boolean isFriend, double distance, double reach,
            int friendColor, int inRangeColor, int outOfRangeColor
    ) {
        if (isFriend) {
            return friendColor;
        }
        return distance <= reach ? inRangeColor : outOfRangeColor;
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }

        Vec3d eyePos = mc.player.getEyePos();
        double maxDistSq = range.get() * range.get();
        float tickDelta = event.getTickDelta();
        NeonClient neon = NeonClient.getInstance();
        FriendManager friends = neon != null ? neon.getFriendManager() : null;

        for (Entity entity : mc.world.getEntities()) {
            if (entity == mc.player || !(entity instanceof LivingEntity)) {
                continue;
            }
            if (playersOnly.get() && !(entity instanceof PlayerEntity)) {
                continue;
            }
            if (!entity.isAlive() || entity.squaredDistanceTo(mc.player) > maxDistSq) {
                continue;
            }

            Box box = WorldDraw.lerpedBox(entity, tickDelta);
            double dist = computeEyeDistanceToBox(
                    eyePos.x, eyePos.y, eyePos.z,
                    box.minX, box.minY, box.minZ,
                    box.maxX, box.maxY, box.maxZ
            );
            boolean isFriend = entity instanceof PlayerEntity p
                    && friends != null
                    && friends.isFriend(p.getGameProfile().name());

            int color = selectHitboxColor(
                    isFriend, dist, reach.get(),
                    friendColor.get(), inRangeColor.get(), outOfRangeColor.get()
            );
            WorldDraw.box(box, color);

            if (showEyeHeight.get()) {
                double eyeY = box.minY + entity.getStandingEyeHeight();
                Box eyeBand = new Box(box.minX, eyeY - 0.01, box.minZ, box.maxX, eyeY + 0.01, box.maxZ);
                WorldDraw.box(eyeBand, eyeColor.get());
            }

            if (showLookLine.get()) {
                double eyeY = box.minY + entity.getStandingEyeHeight();
                Vec3d start = new Vec3d((box.minX + box.maxX) * 0.5, eyeY, (box.minZ + box.maxZ) * 0.5);
                Vec3d look = entity.getRotationVec(tickDelta);
                WorldDraw.line(start, start.add(look.multiply(2.0)), 0xFF38BDF8, 1.5f);
            }
        }
    }
}
