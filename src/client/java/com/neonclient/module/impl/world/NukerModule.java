package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BlockListSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Tier 5 World module: rate-limited area block breaker respecting reach,
 * breaking progress, and {@link BlockListSetting} filters.
 */
public class NukerModule extends Module {
    public enum FilterMode {
        ALL,
        WHITELIST,
        BLACKLIST
    }

    private final NumberSetting range = addSetting(
            new NumberSetting("Range", "Radius around player in blocks", 3.5, 1.0, 5.0, 0.5)
    );
    private final NumberSetting blocksPerTick = addSetting(
            new NumberSetting("BlocksPerTick", "Maximum break updates per tick", 1.0, 1.0, 6.0, 1.0)
    );
    private final EnumSetting<FilterMode> filterMode = addSetting(
            new EnumSetting<>("Filter", "Block filtering mode", FilterMode.ALL)
    );
    private final BlockListSetting blocks = addSetting(
            new BlockListSetting("Blocks", "Target blocks for Whitelist/Blacklist mode", "minecraft:stone", "minecraft:dirt")
    );

    public NukerModule() {
        super("Nuker", "Rate-limited area block miner with reach and block-list filtering", Category.WORLD);
        blocks.visibleWhen(() -> filterMode.get() != FilterMode.ALL);
        setAutoDisableOnDisconnect(true);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.interactionManager == null) {
            return;
        }

        int r = (int) Math.ceil(range.get());
        double maxDistSq = range.get() * range.get();
        BlockPos origin = mc.player.getBlockPos();
        int limit = blocksPerTick.getInt();
        int brokenThisTick = 0;

        for (int dy = r; dy >= 0 && brokenThisTick < limit; dy--) {
            for (int dx = -r; dx <= r && brokenThisTick < limit; dx++) {
                for (int dz = -r; dz <= r && brokenThisTick < limit; dz++) {
                    BlockPos pos = origin.add(dx, dy, dz);
                    if (mc.player.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > maxDistSq) {
                        continue;
                    }
                    BlockState state = mc.world.getBlockState(pos);
                    if (state.isAir() || state.getHardness(mc.world, pos) < 0.0f) {
                        continue;
                    }
                    if (!matchesFilter(state)) {
                        continue;
                    }
                    mc.interactionManager.updateBlockBreakingProgress(pos, Direction.UP);
                    mc.player.swingHand(Hand.MAIN_HAND);
                    brokenThisTick++;
                }
            }
        }
    }

    private boolean matchesFilter(BlockState state) {
        FilterMode mode = filterMode.get();
        if (mode == FilterMode.ALL) {
            return true;
        }
        String id = Registries.BLOCK.getId(state.getBlock()).toString();
        boolean inList = blocks.contains(id);
        return mode == FilterMode.WHITELIST ? inList : !inList;
    }
}
