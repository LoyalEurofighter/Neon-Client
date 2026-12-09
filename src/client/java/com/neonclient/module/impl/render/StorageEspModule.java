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
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Tier 1 Render module: tracks storage block entities via loaded chunks' {@code getBlockEntities()}
 * (cached every 10 ticks, never scanning individual blocks per frame) and renders a compact
 * Sodium/Iris-safe locator list of nearby containers.
 */
public class StorageEspModule extends Module {
    private final NumberSetting chunkRadius = addSetting(
            new NumberSetting("ChunkRadius", "Loaded chunk radius to scan for block entities", 4.0, 1.0, 12.0, 1.0)
    );
    private final BooleanSetting chests = addSetting(new BooleanSetting("Chests", "Track chests and barrels", true));
    private final BooleanSetting enderChests = addSetting(new BooleanSetting("EnderChests", "Track ender chests", true));
    private final BooleanSetting shulkers = addSetting(new BooleanSetting("Shulkers", "Track shulker boxes", true));
    private final BooleanSetting spawners = addSetting(new BooleanSetting("Spawners", "Track mob spawners", true));

    private final List<StorageEntry> cached = new ArrayList<>();
    private int tickCounter = 0;

    public StorageEspModule() {
        super("StorageESP", "Caches loaded chunk block entities to locate nearby storage containers", Category.RENDER);
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        cached.clear();
        tickCounter = 0;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        if (++tickCounter < 10) {
            return;
        }
        tickCounter = 0;
        refreshCache();
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || cached.isEmpty()) {
            return;
        }
        DrawContext ctx = event.getContext();
        int screenH = mc.getWindow().getScaledHeight();
        int maxShown = Math.min(8, cached.size());
        int y = screenH - (maxShown + 1) * 11 - 12;
        int x = 6;

        String header = "Storage (" + cached.size() + ")";
        ctx.fill(x, y, x + mc.textRenderer.getWidth(header) + 8, y + 11, 0x9010141C);
        ctx.drawTextWithShadow(mc.textRenderer, header, x + 4, y + 2, 0xFF00E5FF);
        y += 11;

        for (int i = 0; i < maxShown; i++) {
            StorageEntry entry = cached.get(i);
            String line = entry.label + " (" + entry.pos.getX() + ", " + entry.pos.getY() + ", " + entry.pos.getZ() + ") " + entry.distance + "m";
            int w = mc.textRenderer.getWidth(line) + 8;
            ctx.fill(x, y, x + w, y + 11, 0x8010141C);
            ctx.drawTextWithShadow(mc.textRenderer, line, x + 4, y + 2, entry.color);
            y += 11;
        }
    }

    private void refreshCache() {
        cached.clear();
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        ChunkPos center = mc.player.getChunkPos();
        int r = chunkRadius.getInt();

        for (int cx = center.x - r; cx <= center.x + r; cx++) {
            for (int cz = center.z - r; cz <= center.z + r; cz++) {
                WorldChunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    StorageEntry entry = classify(mc, be);
                    if (entry != null) {
                        cached.add(entry);
                    }
                }
            }
        }
        cached.sort(Comparator.comparingInt(e -> e.distance));
    }

    private StorageEntry classify(MinecraftClient mc, BlockEntity be) {
        String label = null;
        int color = 0xFFFFFFFF;
        if ((be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity) && chests.get()) {
            label = "Chest";
            color = 0xFFFFAA00;
        } else if (be instanceof EnderChestBlockEntity && enderChests.get()) {
            label = "EnderChest";
            color = 0xFFBB66FF;
        } else if (be instanceof ShulkerBoxBlockEntity && shulkers.get()) {
            label = "Shulker";
            color = 0xFFFF66CC;
        } else if (be instanceof MobSpawnerBlockEntity spawner && spawners.get()) {
            String mob = ChunkFinderModule.spawnerMobName(spawner, mc.world);
            label = mob != null ? mob + " Spawner" : "Spawner";
            color = 0xFFFF4444;
        }
        if (label == null) {
            return null;
        }
        BlockPos pos = be.getPos();
        int dist = (int) Math.round(Math.sqrt(mc.player.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)));
        return new StorageEntry(label, pos, dist, color);
    }

    @Override
    protected void onDisable() {
        cached.clear();
    }

    @Override
    protected void onDisconnect() {
        cached.clear();
    }

    @Override
    public String getHudSuffix() {
        return String.valueOf(cached.size());
    }

    private record StorageEntry(String label, BlockPos pos, int distance, int color) {
    }
}
