package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.world.ChunkFinderModule;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.List;

/** Shows each loaded spawner's mob and whether you are inside its 16 block activation range. */
public class SpawnerNametagsModule extends Module {
    private static final double ACTIVATION_RANGE = 16.0;

    private record Tag(BlockPos pos, String mob) { }

    private final NumberSetting range = addSetting(
            new NumberSetting("Range", "Show tags for spawners within this many blocks", 96.0, 16.0, 256.0, 8.0)
    );
    private final BooleanSetting showActivation = addSetting(
            new BooleanSetting("ShowActivation", "Show the 16 block activation range and whether it is active", true)
    );

    private final List<Tag> tags = new ArrayList<>();
    private int ticks;

    public SpawnerNametagsModule() {
        super("SpawnerNametags", "Shows each spawner's mob and activation range over the block", Category.RENDER);
    }

    @Override
    protected void onEnable() {
        ticks = 20;
    }

    @Override
    protected void onDisconnect() {
        tags.clear();
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        tags.clear();
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        if (++ticks < 20) {
            return;
        }
        ticks = 0;
        MinecraftClient mc = getMc();
        tags.clear();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        int r = (int) Math.ceil(range.get() / 16.0);
        ChunkPos center = mc.player.getChunkPos();
        for (int cx = center.x - r; cx <= center.x + r; cx++) {
            for (int cz = center.z - r; cz <= center.z + r; cz++) {
                WorldChunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be.getType() == BlockEntityType.MOB_SPAWNER && be instanceof MobSpawnerBlockEntity s) {
                        String mob = ChunkFinderModule.spawnerMobName(s, mc.world);
                        tags.add(new Tag(be.getPos().toImmutable(), mob == null ? "Unknown" : mob));
                    } else if (be.getType() == BlockEntityType.TRIAL_SPAWNER) {
                        tags.add(new Tag(be.getPos().toImmutable(), "Trial"));
                    }
                }
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        double max = range.get();
        for (Tag t : tags) {
            double dist = Math.sqrt(mc.player.squaredDistanceTo(t.pos.getX() + 0.5, t.pos.getY() + 0.5, t.pos.getZ() + 0.5));
            if (dist > max) {
                continue;
            }
            boolean active = dist <= ACTIVATION_RANGE;
            String text = t.mob + " Spawner";
            if (showActivation.get()) {
                text += active ? " [active]" : String.format(" [%dm to range]", (int) Math.ceil(dist - ACTIVATION_RANGE));
            }
            int color = !showActivation.get() ? 0xFFE04040 : active ? 0xFF55FF55 : 0xFFE0A040;
            WorldDraw.tag(event.getContext(), mc, t.pos.getX() + 0.5, t.pos.getY() + 1.3, t.pos.getZ() + 0.5, text, color, dist);
        }
    }
}
