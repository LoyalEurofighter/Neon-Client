package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.InventoryUtils;
import com.neonclient.util.PacketUtils;
import com.neonclient.util.RotationUtils;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Tier 5 World module: automatically places hotbar blocks beneath the player's feet
 * with edge-face highlight preview (#52), smoothed silent rotations, and paced tower logic (#62).
 */
public class ScaffoldModule extends Module {
    private final BooleanSetting silentRotate = addSetting(
            new BooleanSetting("SilentRotate", "Send server-side look packet toward placed face", true)
    );
    private final NumberSetting rotateSmoothing = addSetting(
            new NumberSetting("RotateSmooth", "Rotation interpolation factor (1.0 = instant)", 0.65, 0.1, 1.0, 0.05)
    );
    private final BooleanSetting tower = addSetting(
            new BooleanSetting("Tower", "Assist vertical pillaring when holding Jump", false)
    );
    private final NumberSetting towerDelayTicks = addSetting(
            new NumberSetting("TowerDelay", "Minimum ticks between tower vertical boosts", 3.0, 0.0, 10.0, 1.0)
    );
    private final BooleanSetting switchBack = addSetting(
            new BooleanSetting("SwitchBack", "Restore previous hotbar slot after placing", true)
    );
    private final BooleanSetting edgeHighlight = addSetting(
            new BooleanSetting("EdgeHighlight", "Highlight the target placement block face while bridging", true)
    );
    private final ColorSetting highlightColor = addSetting(
            new ColorSetting("HighlightColor", "Bridge target face highlight color", 0xFF00E5FF)
    );

    private int towerCooldown = 0;
    private float lastYaw = Float.NaN;
    private float lastPitch = Float.NaN;
    private BlockPos lastHighlightPos = null;

    public ScaffoldModule() {
        super("Scaffold", "Places blocks beneath you with face highlight, smoothed rotations, and paced towering", Category.WORLD);
        setAutoDisableOnDisconnect(true);
        rotateSmoothing.visibleWhen(silentRotate::get);
        towerDelayTicks.visibleWhen(tower::get);
        highlightColor.visibleWhen(edgeHighlight::get);
    }

    @Override
    protected void onDisable() {
        towerCooldown = 0;
        lastYaw = Float.NaN;
        lastPitch = Float.NaN;
        lastHighlightPos = null;
    }

    public static float smoothAngle(float current, float target, double factor) {
        if (Float.isNaN(current)) return target;
        float diff = ((target - current) % 360.0f + 540.0f) % 360.0f - 180.0f;
        float f = (float) Math.max(0.05, Math.min(1.0, factor));
        return current + diff * f;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.interactionManager == null) {
            return;
        }
        if (towerCooldown > 0) {
            towerCooldown--;
        }

        BlockPos below = mc.player.getBlockPos().down();
        if (!mc.world.getBlockState(below).isReplaceable()) {
            lastHighlightPos = null;
            return;
        }
        lastHighlightPos = below;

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
            lastYaw = smoothAngle(Float.isNaN(lastYaw) ? mc.player.getYaw() : lastYaw, rot.yaw(), rotateSmoothing.get());
            lastPitch = smoothAngle(Float.isNaN(lastPitch) ? mc.player.getPitch() : lastPitch, rot.pitch(), rotateSmoothing.get());
            PacketUtils.send(new PlayerMoveC2SPacket.LookAndOnGround(
                    lastYaw, lastPitch, mc.player.isOnGround(), mc.player.horizontalCollision
            ));
        }

        int prevSlot = mc.player.getInventory().getSelectedSlot();
        if (prevSlot != blockSlot) {
            mc.player.getInventory().setSelectedSlot(blockSlot);
        }

        BlockHitResult bhr = new BlockHitResult(hitPos, target.placeFace, target.neighborPos, false);
        mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, bhr);
        mc.player.swingHand(Hand.MAIN_HAND);

        if (tower.get() && towerCooldown <= 0 && mc.options.jumpKey.isPressed() && !mc.player.isOnGround()) {
            Vec3d vel = mc.player.getVelocity();
            mc.player.setVelocity(vel.x, 0.42, vel.z);
            towerCooldown = towerDelayTicks.getInt();
        }

        if (switchBack.get() && prevSlot != blockSlot) {
            mc.player.getInventory().setSelectedSlot(prevSlot);
        }
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (!edgeHighlight.get() || lastHighlightPos == null) return;
        Box box = new Box(
                lastHighlightPos.getX(), lastHighlightPos.getY(), lastHighlightPos.getZ(),
                lastHighlightPos.getX() + 1.0, lastHighlightPos.getY() + 1.0, lastHighlightPos.getZ() + 1.0
        );
        WorldDraw.box(box, highlightColor.get());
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
