package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.util.InventoryUtils;
import com.neonclient.util.PacketUtils;
import com.neonclient.util.RotationUtils;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Tier 5 World module: automatically places hotbar blocks beneath the player's feet
 * using neighbor face validation, silent server-side rotations, and optional tower logic.
 */
public class ScaffoldModule extends Module {
    private final BooleanSetting silentRotate = addSetting(
            new BooleanSetting("SilentRotate", "Send server-side look packet toward placed face", true)
    );
    private final BooleanSetting tower = addSetting(
            new BooleanSetting("Tower", "Assist vertical pillaring when holding Jump", false)
    );
    private final BooleanSetting switchBack = addSetting(
            new BooleanSetting("SwitchBack", "Restore previous hotbar slot after placing", true)
    );

    public ScaffoldModule() {
        super("Scaffold", "Places blocks beneath you with face validation and silent rotations", Category.WORLD);
        setAutoDisableOnDisconnect(true);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.interactionManager == null) {
            return;
        }

        BlockPos below = mc.player.getBlockPos().down();
        if (!mc.world.getBlockState(below).isReplaceable()) {
            return;
        }

        int blockSlot = InventoryUtils.findHotbarSlot(stack -> !stack.isEmpty() && stack.getItem() instanceof BlockItem);
        if (blockSlot == -1) {
            return;
        }

        PlacementTarget target = findNeighborSupport(mc, below);
        if (target == null) {
            return;
        }

        Vec3d hitPos = Vec3d.ofCenter(target.neighborPos)
                .add(target.placeFace.getOffsetX() * 0.5, target.placeFace.getOffsetY() * 0.5, target.placeFace.getOffsetZ() * 0.5);

        if (silentRotate.get()) {
            RotationUtils.Rotation rot = RotationUtils.getRotationTo(
                    mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(),
                    hitPos.x, hitPos.y, hitPos.z
            );
            PacketUtils.send(new PlayerMoveC2SPacket.LookAndOnGround(
                    rot.yaw(), rot.pitch(), mc.player.isOnGround(), mc.player.horizontalCollision
            ));
        }

        int prevSlot = mc.player.getInventory().getSelectedSlot();
        if (prevSlot != blockSlot) {
            mc.player.getInventory().setSelectedSlot(blockSlot);
        }

        BlockHitResult bhr = new BlockHitResult(hitPos, target.placeFace, target.neighborPos, false);
        mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, bhr);
        mc.player.swingHand(Hand.MAIN_HAND);

        if (tower.get() && mc.options.jumpKey.isPressed() && !mc.player.isOnGround()) {
            Vec3d vel = mc.player.getVelocity();
            mc.player.setVelocity(vel.x, 0.42, vel.z);
        }

        if (switchBack.get() && prevSlot != blockSlot) {
            mc.player.getInventory().setSelectedSlot(prevSlot);
        }
    }

    private static PlacementTarget findNeighborSupport(MinecraftClient mc, BlockPos targetPos) {
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = targetPos.offset(dir);
            BlockState state = mc.world.getBlockState(neighbor);
            if (!state.isAir() && !state.isReplaceable()) {
                return new PlacementTarget(neighbor, dir.getOpposite());
            }
        }
        return null;
    }

    private record PlacementTarget(BlockPos neighborPos, Direction placeFace) {
    }
}
