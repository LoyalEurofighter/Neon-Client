package com.neonclient.module.impl.world;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.PacketUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/** Feature #49: One-tap module/hotkey that requests server resync for nearby blocks to clear ghost blocks. */
public class AntiGhostBlockModule extends Module {
    public final NumberSetting radius = addSetting(
            new NumberSetting("Radius", "Cubic radius around the player to resync (blocks)", 3.0, 1.0, 5.0, 1.0)
    );

    public AntiGhostBlockModule() {
        super("AntiGhostBlock", "Triggers a server block-state resync around you to clear client ghost blocks", Category.WORLD);
        setDrawn(false);
    }

    public static int computeBlockVolume(int radius) {
        int r = Math.max(1, Math.min(5, radius));
        int side = r * 2 + 1;
        return side * side * side;
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = getMc();
        if (mc != null && mc.player != null && mc.world != null && mc.getNetworkHandler() != null) {
            BlockPos center = mc.player.getBlockPos();
            int r = Math.max(1, Math.min(5, radius.getInt()));
            int sent = 0;
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        BlockPos pos = center.add(dx, dy, dz);
                        PacketUtils.send(new PlayerActionC2SPacket(
                                PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK, pos, Direction.UP
                        ));
                        sent++;
                    }
                }
            }
            ChatUtils.info("Requested ghost-block resync for " + sent + " nearby blocks.");
        }
        setEnabled(false);
    }
}
