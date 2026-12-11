package com.neonclient.module.impl.render;

import com.neonclient.event.events.Render3DEvent;
import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/** Tracer lines from your crosshair (or the bottom of the screen) to entities. */
public class TracersModule extends Module {
    private final BooleanSetting players = addSetting(new BooleanSetting("Players", "Tracers to players", true));
    private final BooleanSetting hostiles = addSetting(new BooleanSetting("Hostiles", "Tracers to hostile mobs", false));
    private final BooleanSetting passives = addSetting(new BooleanSetting("Passives", "Tracers to passive mobs", false));
    private final BooleanSetting items = addSetting(new BooleanSetting("Items", "Tracers to dropped items", false));
    private final ColorSetting playerColor = addSetting(new ColorSetting("PlayerColor", "Player tracer color", 0xFF00E5FF));
    private final ColorSetting friendColor = addSetting(new ColorSetting("FriendColor", "Friend tracer color", 0xFF00FF88));
    private final ColorSetting hostileColor = addSetting(new ColorSetting("HostileColor", "Hostile tracer color", 0xFFFF4444));
    private final ColorSetting passiveColor = addSetting(new ColorSetting("PassiveColor", "Passive tracer color", 0xFF88FF88));
    private final ColorSetting itemColor = addSetting(new ColorSetting("ItemColor", "Item tracer color", 0xFFFFD34D));
    private final NumberSetting maxDistance = addSetting(
            new NumberSetting("MaxDistance", "Ignore entities farther than this (0 = no limit)", 128.0, 0.0, 512.0, 8.0)
    );
    private final BooleanSetting fromBottom = addSetting(
            new BooleanSetting("FromBottom", "Start at the bottom of the screen instead of the crosshair", false)
    );
    private final BooleanSetting toFeet = addSetting(
            new BooleanSetting("ToFeet", "Aim at the feet instead of the body", false)
    );
    private final BooleanSetting distanceFade = addSetting(
            new BooleanSetting("DistanceFade", "Far tracers are more transparent", true)
    );

    public TracersModule() {
        super("Tracers", "Draws lines to players, mobs and items", Category.RENDER);
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        NeonClient neon = NeonClient.getInstance();
        FriendManager friends = neon != null ? neon.getFriendManager() : null;
        float delta = event.getTickDelta();
        double max = maxDistance.get();
        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player || !e.isAlive()) {
                continue;
            }
            int color;
            if (e instanceof PlayerEntity p) {
                if (!players.get()) continue;
                color = friends != null && friends.isFriend(p.getGameProfile().name()) ? friendColor.get() : playerColor.get();
            } else if (e instanceof HostileEntity) {
                if (!hostiles.get()) continue;
                color = hostileColor.get();
            } else if (e instanceof PassiveEntity) {
                if (!passives.get()) continue;
                color = passiveColor.get();
            } else if (e instanceof ItemEntity) {
                if (!items.get()) continue;
                color = itemColor.get();
            } else {
                continue;
            }
            double dist = mc.player.distanceTo(e);
            if (max > 0.0 && dist > max) {
                continue;
            }
            int alpha = distanceFade.get() ? (int) Math.max(70.0, 255.0 - dist * 1.2) : 230;
            Vec3d p = e.getLerpedPos(delta);
            double y = toFeet.get() ? p.y : p.y + e.getHeight() * 0.5;
            WorldDraw.tracer(mc, fromBottom.get(), p.x, y, p.z, WorldDraw.alpha(color, alpha));
        }
    }
}
