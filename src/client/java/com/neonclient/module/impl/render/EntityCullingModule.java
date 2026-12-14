package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

/** Feature #45: Distance and occlusion entity culling to boost FPS in dense mob farms or hubs. */
public class EntityCullingModule extends Module {
    public final NumberSetting maxDistance = addSetting(
            new NumberSetting("MaxDistance", "Skip rendering non-player entities beyond this distance (blocks)", 48.0, 12.0, 128.0, 4.0)
    );
    public final BooleanSetting keepPlayers = addSetting(
            new BooleanSetting("KeepPlayers", "Never cull other players", true)
    );
    public final BooleanSetting keepNametagged = addSetting(
            new BooleanSetting("KeepNametagged", "Never cull entities with custom names", true)
    );

    public EntityCullingModule() {
        super("EntityCulling", "Skips rendering distant non-player entities to improve FPS in farms and hubs", Category.RENDER);
    }

    public static boolean shouldCullByDistance(double distSq, double maxDistance, boolean isExempt) {
        if (isExempt) return false;
        double limit = Math.max(4.0, maxDistance);
        return distSq > (limit * limit);
    }

    public boolean shouldCull(Entity entity, double camX, double camY, double camZ) {
        if (!isEnabled() || entity == null) return false;
        MinecraftClient mc = getMc();
        if (mc != null && entity == mc.player) return false;
        boolean exempt = (keepPlayers.get() && entity instanceof PlayerEntity)
                || (keepNametagged.get() && entity.hasCustomName());
        double dx = entity.getX() - camX;
        double dy = entity.getY() - camY;
        double dz = entity.getZ() - camZ;
        return shouldCullByDistance(dx * dx + dy * dy + dz * dz, maxDistance.get(), exempt);
    }
}
