package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.NonNbtCache;
import com.neonclient.util.WorldDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.SetTradeOffersS2CPacket;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.TradeOffer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Feature #54: Displays villager profession, level, and non-NBT cached trade summary
 * (intercepted from {@link SetTradeOffersS2CPacket} when trading) above hovered villagers.
 */
public class VillagerTradePeekModule extends Module {
    public final NumberSetting range = addSetting(
            new NumberSetting("Range", "Maximum range to show villager profession & level tag", 12.0, 4.0, 32.0, 1.0)
    );

    private UUID lastLookedVillagerUuid = null;

    public VillagerTradePeekModule() {
        super("VillagerTradePeek", "Shows villager profession, tier & remembered trades above villagers", Category.RENDER);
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
    private void onPacketReceive(PacketEvent.Receive event) {
        if (!(event.getPacket() instanceof SetTradeOffersS2CPacket packet)) return;
        UUID targetUuid = lastLookedVillagerUuid;
        if (targetUuid == null) return;

        List<String> highlights = new ArrayList<>();
        List<String> fallback = new ArrayList<>();
        for (TradeOffer offer : packet.getOffers()) {
            ItemStack sell = offer.getSellItem();
            if (sell == null || sell.isEmpty()) continue;
            int emCost = offer.getDisplayedFirstBuyItem().isOf(Items.EMERALD)
                    ? offer.getDisplayedFirstBuyItem().getCount() : 0;
            String costSuffix = emCost > 0 ? " (" + emCost + " em)" : "";

            if (sell.isOf(Items.ENCHANTED_BOOK)) {
                ItemEnchantmentsComponent ench = sell.get(DataComponentTypes.STORED_ENCHANTMENTS);
                if (ench != null && !ench.isEmpty()) {
                    var first = ench.getEnchantmentEntries().iterator().next();
                    String enchName = first.getKey().getKey().map(k -> k.getValue().getPath()).orElse("book");
                    String nice = Character.toUpperCase(enchName.charAt(0)) + enchName.substring(1).replace('_', ' ');
                    int lvl = first.getIntValue();
                    highlights.add(nice + (lvl > 1 ? " " + lvl : "") + costSuffix);
                    continue;
                }
            }
            fallback.add(sell.getName().getString() + costSuffix);
        }

        String summary = NonNbtCache.formatTradeSummary(!highlights.isEmpty() ? highlights : fallback);
        if (!summary.isEmpty()) {
            NonNbtCache.putVillagerTradeSummary(targetUuid, summary);
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null
                || mc.options.hudHidden || mc.getDebugHud().shouldShowDebugHud()) {
            return;
        }
        if (!(mc.crosshairTarget instanceof EntityHitResult ehr)) return;
        Entity target = ehr.getEntity();
        if (!(target instanceof VillagerEntity villager)) return;
        if (mc.player.distanceTo(villager) > range.get()) return;

        lastLookedVillagerUuid = villager.getUuid();
        var data = villager.getVillagerData();
        String profId = data.profession().getKey().map(k -> k.getValue().toString()).orElse("none");
        String label = formatVillagerBadge(profId, data.level());
        String cachedTrade = NonNbtCache.getVillagerTradeSummary(villager.getUuid());
        if (cachedTrade != null && !cachedTrade.isEmpty()) {
            label += " — " + cachedTrade;
        }
        float delta = event.getTickCounter().getTickProgress(true);
        Vec3d pos = villager.getLerpedPos(delta);
        WorldDraw.label(event.getContext(), mc, pos.x, pos.y + villager.getHeight() + 0.55, pos.z, label, 0xFF38BDF8);
    }
}
