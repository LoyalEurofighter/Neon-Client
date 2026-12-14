package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.InventoryUtils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.block.NetherWartBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Anticheat-Lab / High-Risk: harvests mature crops (Wheat, Carrots, Potatoes, Beetroots,
 * Nether Wart) within range and optionally replants with randomized delay bounds and
 * {@code currentScreen == null} safety guard.
 */
public class AutoFarmModule extends Module {
    private final NumberSetting range = addSetting(
            new NumberSetting("Range", "Block reach radius for harvesting/replanting", 4.0, 2.0, 5.5, 0.5)
    );
    private final BooleanSetting replant = addSetting(
            new BooleanSetting("Replant", "Automatically replant seeds/crops from hotbar", true)
    );
    private final NumberSetting minDelayMs = addSetting(
            new NumberSetting("MinDelayMs", "Minimum randomized action delay (ms)", 120.0, 50.0, 1000.0, 10.0)
    );
    private final NumberSetting maxDelayMs = addSetting(
            new NumberSetting("MaxDelayMs", "Maximum randomized action delay (ms)", 260.0, 50.0, 1500.0, 10.0)
    );

    private long nextActionAtMs;

    public AutoFarmModule() {
        super("AutoFarm", "Harvests mature crops and replants with randomized delays", Category.WORLD);
    }

    @Override
    protected void onDisable() {
        nextActionAtMs = 0L;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.interactionManager == null || mc.currentScreen != null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now < nextActionAtMs) {
            return;
        }

        int r = (int) Math.ceil(range.get());
        double maxDistSq = range.get() * range.get();
        BlockPos origin = mc.player.getBlockPos();

        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos pos = origin.add(dx, dy, dz);
                    if (mc.player.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > maxDistSq) {
                        continue;
                    }
                    BlockState state = mc.world.getBlockState(pos);
                    if (isMatureCrop(state)) {
                        mc.interactionManager.attackBlock(pos, Direction.UP);
                        mc.player.swingHand(Hand.MAIN_HAND);
                        nextActionAtMs = now + randomDelayMs();
                        return;
                    }
                    if (replant.get() && state.isAir()) {
                        Block soil = mc.world.getBlockState(pos.down()).getBlock();
                        Item seed = findSeedForSoil(soil);
                        if (seed != null) {
                            int slot = InventoryUtils.findHotbarItem(seed);
                            if (slot != -1) {
                                int prev = mc.player.getInventory().getSelectedSlot();
                                mc.player.getInventory().setSelectedSlot(slot);
                                BlockHitResult hit = new BlockHitResult(
                                        Vec3d.ofCenter(pos.down()).add(0, 0.5, 0),
                                        Direction.UP, pos.down(), false
                                );
                                mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
                                mc.player.swingHand(Hand.MAIN_HAND);
                                mc.player.getInventory().setSelectedSlot(prev);
                                nextActionAtMs = now + randomDelayMs();
                                return;
                            }
                        }
                    }
                }
            }
        }
    }

    private static boolean isMatureCrop(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof CropBlock crop) {
            return crop.isMature(state);
        }
        if (block instanceof NetherWartBlock) {
            return state.get(NetherWartBlock.AGE) >= 3;
        }
        return false;
    }

    private static Item findSeedForSoil(Block soil) {
        if (soil == Blocks.FARMLAND) {
            if (InventoryUtils.findHotbarItem(Items.WHEAT_SEEDS) != -1) return Items.WHEAT_SEEDS;
            if (InventoryUtils.findHotbarItem(Items.CARROT) != -1) return Items.CARROT;
            if (InventoryUtils.findHotbarItem(Items.POTATO) != -1) return Items.POTATO;
            if (InventoryUtils.findHotbarItem(Items.BEETROOT_SEEDS) != -1) return Items.BEETROOT_SEEDS;
        } else if (soil == Blocks.SOUL_SAND) {
            if (InventoryUtils.findHotbarItem(Items.NETHER_WART) != -1) return Items.NETHER_WART;
        }
        return null;
    }

    private long randomDelayMs() {
        long min = minDelayMs.getInt();
        long max = Math.max(min, maxDelayMs.getInt());
        return min == max ? min : ThreadLocalRandom.current().nextLong(min, max + 1);
    }
}
