package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.world.ChunkFinderModule;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.NonNbtCache;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Shows each loaded spawner's mob and whether you are inside its 16 block activation range.
 * Includes non-NBT fallbacks (ChunkSection BlockState scan + EntitySpawnS2CPacket mob inference)
 * for servers that strip BlockEntity or SpawnData NBT.
 */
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
        super("SpawnerNametags", "Shows each spawner's mob and activation range (with non-NBT inference)", Category.RENDER);
    }

    @Override
    protected void onEnable() {
        ticks = 20;
    }

    @Override
    protected void onDisconnect() {
        tags.clear();
        NonNbtCache.clearAll();
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        tags.clear();
        NonNbtCache.clearAll();
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (!(event.getPacket() instanceof EntitySpawnS2CPacket pkt)) return;
        if (tags.isEmpty()) return;
        String mobName = pkt.getEntityType().getName().getString();
        if (mobName == null || mobName.isBlank()) return;
        for (int i = 0; i < tags.size(); i++) {
            Tag t = tags.get(i);
            if (NonNbtCache.isWithinSpawnerVolume(t.pos.getX(), t.pos.getY(), t.pos.getZ(), pkt.getX(), pkt.getY(), pkt.getZ())) {
                NonNbtCache.recordInferredSpawnerMob(t.pos.asLong(), mobName);
                if ("Unknown".equals(t.mob)) {
                    tags.set(i, new Tag(t.pos, mobName + "*"));
                }
            }
        }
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
        Set<Long> seen = new HashSet<>();
        for (int cx = center.x - r; cx <= center.x + r; cx++) {
            for (int cz = center.z - r; cz <= center.z + r; cz++) {
                WorldChunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be.getType() == BlockEntityType.MOB_SPAWNER && be instanceof MobSpawnerBlockEntity s) {
                        BlockPos pos = be.getPos().toImmutable();
                        seen.add(pos.asLong());
                        String mob = ChunkFinderModule.spawnerMobName(s, mc.world);
                        if (mob == null) {
                            String inferred = NonNbtCache.getInferredSpawnerMob(pos.asLong());
                            mob = inferred != null ? inferred + "*" : "Unknown";
                        }
                        tags.add(new Tag(pos, mob));
                    } else if (be.getType() == BlockEntityType.TRIAL_SPAWNER) {
                        BlockPos pos = be.getPos().toImmutable();
                        seen.add(pos.asLong());
                        tags.add(new Tag(pos, "Trial"));
                    }
                }
                // Non-NBT BlockState fallback if server stripped BlockEntities from chunk packets
                scanSectionSpawners(chunk, seen);
            }
        }
    }

    private void scanSectionSpawners(WorldChunk chunk, Set<Long> seen) {
        ChunkSection[] sections = chunk.getSectionArray();
        int bottomY = chunk.getBottomY();
        int baseX = chunk.getPos().getStartX();
        int baseZ = chunk.getPos().getStartZ();
        for (int sIdx = 0; sIdx < sections.length; sIdx++) {
            ChunkSection sec = sections[sIdx];
            if (sec == null || sec.isEmpty()) continue;
            if (!sec.hasAny(st -> st.isOf(Blocks.SPAWNER) || st.isOf(Blocks.TRIAL_SPAWNER))) continue;
            int baseY = bottomY + (sIdx << 4);
            for (int lx = 0; lx < 16; lx++) {
                for (int ly = 0; ly < 16; ly++) {
                    for (int lz = 0; lz < 16; lz++) {
                        BlockState st = sec.getBlockState(lx, ly, lz);
                        if (!st.isOf(Blocks.SPAWNER) && !st.isOf(Blocks.TRIAL_SPAWNER)) continue;
                        BlockPos pos = new BlockPos(baseX + lx, baseY + ly, baseZ + lz);
                        if (!seen.add(pos.asLong())) continue;
                        if (st.isOf(Blocks.TRIAL_SPAWNER)) {
                            tags.add(new Tag(pos, "Trial"));
                        } else {
                            String inferred = NonNbtCache.getInferredSpawnerMob(pos.asLong());
                            tags.add(new Tag(pos, inferred != null ? inferred + "*" : "Unknown"));
                        }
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
