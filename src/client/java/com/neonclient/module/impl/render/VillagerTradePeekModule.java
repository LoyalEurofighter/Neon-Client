package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;

/** Feature #54: Displays villager profession, level, and cached trade summary above hovered villagers. */
public class VillagerTradePeekModule extends Module {
    public final NumberSetting range = addSetting(
            new NumberSetting("Range", "Maximum range to show villager profession & level tag", 12.0, 4.0, 32.0, 1.0)
    );

    public VillagerTradePeekModule() {
        super("VillagerTradePeek", "Shows villager profession and tier above villagers when looking at them", Category.RENDER);
    }

    public static String formatVillagerBadge(String professionId, int level) {
        String prof = professionId == null || professionId.isBlank() ? "Unemployed" : professionId;
        int colon = prof.indexOf(':');
        if (colon >= 0) prof = prof.substring(colon + 1);
        if (!prof.isEmpty()) {
            prof = Character.toUpperCase(prof.charAt(0)) + prof.substring(1);
        }
        String tier = switch (level) {
            case 1 -> "Novice";
            case 2 -> "Apprentice";
            case 3 -> "Journeyman";
            case 4 -> "Expert";
            case 5 -> "Master";
            default -> "Lv." + Math.max(1, level);
        };
        return prof + " [" + tier + "]";
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) return;
        if (!(mc.crosshairTarget instanceof EntityHitResult ehr)) return;
        Entity target = ehr.getEntity();
        if (!(target instanceof VillagerEntity villager)) return;
        if (mc.player.distanceTo(villager) > range.get()) return;

        var data = villager.getVillagerData();
        String profId = data.profession().getKey().map(k -> k.getValue().toString()).orElse("none");
        String label = formatVillagerBadge(profId, data.level());
        float delta = event.getTickCounter().getTickProgress(true);
        Vec3d pos = villager.getLerpedPos(delta);
        WorldDraw.label(event.getContext(), mc, pos.x, pos.y + villager.getHeight() + 0.55, pos.z, label, 0xFF38BDF8);
    }
}
