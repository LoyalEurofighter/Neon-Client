package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.RotationUtils;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Auto Debris Miner (original implementation).
 *
 * <p>Looks for Ancient Debris in the chunks the server has sent us, picks the nearest one, digs a
 * 1x2 tunnel (stairs when the height differs) until it is in reach, mines it with the best pickaxe
 * in the hotbar, walks over to collect the drop, then moves on to the next one.
 *
 * <p>It only uses block data the client already has. It does not predict hidden ores, so servers
 * that hide ores from the client (anti-xray) will simply show nothing to mine. Safe Mode refuses to
 * break anything next to lava and refuses steps with a deep drop.
 */
public class AutoDebrisMinerModule extends Module {
    private enum State {
        IDLE,
        MINING,
        COLLECTING
    }

    private final NumberSetting searchRadius = addSetting(
            new NumberSetting("SearchRadius", "How far (blocks) to look for Ancient Debris", 48.0, 8.0, 128.0, 8.0)
    );
    private final NumberSetting minY = addSetting(
            new NumberSetting("MinY", "Lowest Y to look for debris", 8.0, 0.0, 120.0, 1.0)
    );
    private final NumberSetting maxY = addSetting(
            new NumberSetting("MaxY", "Highest Y to look for debris", 119.0, 8.0, 127.0, 1.0)
    );
    private final NumberSetting reach = addSetting(
            new NumberSetting("Reach", "Max distance to a block that gets mined", 4.0, 2.5, 4.5, 0.25)
    );
    private final NumberSetting turnSpeed = addSetting(
            new NumberSetting("TurnSpeed", "Max degrees per tick the camera turns (180 = instant)", 45.0, 5.0, 180.0, 5.0)
    );
    private final BooleanSetting collect = addSetting(
            new BooleanSetting("Collect", "Walk to the mined spot to pick up the drop", true)
    );
    private final BooleanSetting safeMode = addSetting(
            new BooleanSetting("SafeMode", "Never break next to lava, skip debris near lava, avoid deep drops", true)
    );
    private final BooleanSetting netherOnly = addSetting(
            new BooleanSetting("NetherOnly", "Only run in the Nether", true)
    );
    private final NumberSetting minHealth = addSetting(
            new NumberSetting("MinHealth", "Stop when health drops to this value or below (0 = off)", 8.0, 0.0, 20.0, 1.0)
    );
    private final BooleanSetting stopWhenFull = addSetting(
            new BooleanSetting("StopWhenFull", "Stop when the inventory has no free slot", true)
    );
    private final NumberSetting minDurability = addSetting(
            new NumberSetting("MinDurability", "Do not use pickaxes with this durability or less left", 10.0, 0.0, 100.0, 1.0)
    );
    private final BooleanSetting chatAlert = addSetting(
            new BooleanSetting("ChatAlert", "Print progress and stop reasons in chat", true)
    );

    private static final int MINE_TIMEOUT_TICKS = 1800;
    private static final int COLLECT_TIMEOUT_TICKS = 160;
    private static final int STUCK_TICKS = 100;

    private final Set<Long> scannedChunks = new HashSet<>();
    private final Map<Long, List<BlockPos>> debrisByChunk = new HashMap<>();
    private final Set<BlockPos> unreachable = new HashSet<>();

    private State state = State.IDLE;
    private BlockPos target;
    private BlockPos collectGoal;
    private int stateTicks;
    private int stuckTicks;
    private BlockPos lastFeet;
    private boolean workedThisTick;
    private int minedCount;
    private int evictTimer;

    public AutoDebrisMinerModule() {
        super("AutoDebrisMiner", "Finds Ancient Debris in loaded chunks, tunnels to it, mines and collects it", Category.WORLD);
        setAutoDisableOnDisconnect(true);
        setAutoDisableOnDeath(true);

        searchRadius.onChanged(v -> resetScan());
        minY.onChanged(v -> resetScan());
        maxY.onChanged(v -> resetScan());
    }

    @Override
    protected void onEnable() {
        resetAll();
        minedCount = 0;
        MinecraftClient mc = getMc();
        if (!isInGame() || mc == null) {
            return;
        }
        if (netherOnly.get() && mc.world.getRegistryKey() != World.NETHER) {
            stopWith("AutoDebrisMiner works in the Nether only (turn off NetherOnly to change that).");
            return;
        }
        if (findPickaxeSlot(mc, Blocks.ANCIENT_DEBRIS.getDefaultState()) == -1) {
            stopWith("Put a diamond or netherite pickaxe in your hotbar first.");
        }
    }

    @Override
    protected void onDisable() {
        releaseControls();
        resetAll();
    }

    @Override
    protected void onDisconnect() {
        resetAll();
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        resetAll();
    }

    @Override
    public String getHudSuffix() {
        int known = 0;
        for (List<BlockPos> list : debrisByChunk.values()) {
            known += list.size();
        }
        return known + " | " + minedCount;
    }

    // ---- main loop ---------------------------------------------------------------------------

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.interactionManager == null) {
            return;
        }
        if (mc.currentScreen != null) {
            releaseControls();
            return;
        }
        if (netherOnly.get() && mc.world.getRegistryKey() != World.NETHER) {
            stopWith("Left the Nether, stopping.");
            return;
        }
        if (minHealth.getInt() > 0 && mc.player.getHealth() <= minHealth.getInt()) {
            stopWith("Health is low, stopping.");
            return;
        }
        if (stopWhenFull.get() && mc.player.getInventory().getEmptySlot() == -1) {
            stopWith("Inventory is full, stopping.");
            return;
        }

        scanChunks(mc);
        workedThisTick = false;

        switch (state) {
            case IDLE -> {
                releaseControls();
                target = pickTarget(mc);
                if (target != null) {
                    state = State.MINING;
                    stateTicks = 0;
                    stuckTicks = 0;
                    lastFeet = null;
                    if (chatAlert.get()) {
                        ChatUtils.info(String.format("Going for Ancient Debris at %d, %d, %d",
                                target.getX(), target.getY(), target.getZ()));
                    }
                }
            }
            case MINING -> tickMining(mc);
            case COLLECTING -> tickCollecting(mc);
        }

        trackStuck(mc);
    }

    private void tickMining(MinecraftClient mc) {
        if (target == null) {
            state = State.IDLE;
            return;
        }
        if (mc.world.getBlockState(target).getBlock() != Blocks.ANCIENT_DEBRIS) {
            // Broken (by us) or replaced
            minedCount++;
            removeKnown(target);
            if (chatAlert.get()) {
                ChatUtils.success("Mined Ancient Debris (" + minedCount + " total)");
            }
            if (collect.get()) {
                collectGoal = target;
                state = State.COLLECTING;
                stateTicks = 0;
            } else {
                state = State.IDLE;
            }
            target = null;
            releaseControls();
            return;
        }
        if (++stateTicks > MINE_TIMEOUT_TICKS) {
            giveUp("Took too long, skipping this debris.");
            return;
        }
        if (safeMode.get() && lavaNear(mc, target, 2)) {
            giveUp("Lava next to the debris, skipping it.");
            return;
        }
        if (!approach(mc, target, true)) {
            giveUp("Can't reach it safely, skipping it.");
        }
    }

    private void tickCollecting(MinecraftClient mc) {
        if (collectGoal == null || ++stateTicks > COLLECT_TIMEOUT_TICKS) {
            state = State.IDLE;
            collectGoal = null;
            releaseControls();
            return;
        }
        BlockPos feet = mc.player.getBlockPos();
        if (Math.abs(feet.getX() - collectGoal.getX()) <= 1
                && Math.abs(feet.getZ() - collectGoal.getZ()) <= 1
                && Math.abs(feet.getY() - collectGoal.getY()) <= 1) {
            state = State.IDLE;
            collectGoal = null;
            releaseControls();
            return;
        }
        if (!approach(mc, collectGoal, false)) {
            state = State.IDLE;
            collectGoal = null;
            releaseControls();
        }
    }

    /** Skips the current target and goes back to idle. */
    private void giveUp(String reason) {
        if (target != null) {
            unreachable.add(target);
        }
        if (chatAlert.get()) {
            ChatUtils.warn(reason);
        }
        target = null;
        state = State.IDLE;
        releaseControls();
    }

    private void trackStuck(MinecraftClient mc) {
        if (state == State.IDLE) {
            stuckTicks = 0;
            return;
        }
        BlockPos feet = mc.player.getBlockPos();
        if (workedThisTick || lastFeet == null || !feet.equals(lastFeet)) {
            stuckTicks = 0;
        } else {
            stuckTicks++;
        }
        lastFeet = feet;
        if (stuckTicks > STUCK_TICKS) {
            stuckTicks = 0;
            if (state == State.MINING) {
                giveUp("Stuck, skipping this debris.");
            } else {
                state = State.IDLE;
                collectGoal = null;
                releaseControls();
            }
        }
    }

    // ---- moving and mining -------------------------------------------------------------------

    /**
     * One tick of getting closer to {@code goal}. With {@code reachMine} the module first tries to
     * mine along the line of sight when the goal is within reach; otherwise it digs/walks a step.
     *
     * @return false if the next step is unsafe or impossible
     */
    private boolean approach(MinecraftClient mc, BlockPos goal, boolean reachMine) {
        if (reachMine) {
            Vec3d eye = mc.player.getEyePos();
            Vec3d center = Vec3d.ofCenter(goal);
            BlockHitResult hit = mc.world.raycast(new RaycastContext(
                    eye, center, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                BlockPos hitPos = hit.getBlockPos();
                if (eye.distanceTo(Vec3d.ofCenter(hitPos)) <= reach.get()) {
                    releaseMovement();
                    return mineBlock(mc, hitPos);
                }
            }
        }
        return walkStep(mc, goal);
    }

    /** Digs (if needed) and walks one step toward the goal, using stairs for height differences. */
    private boolean walkStep(MinecraftClient mc, BlockPos goal) {
        BlockPos feet = mc.player.getBlockPos();
        int dx = goal.getX() - feet.getX();
        int dz = goal.getZ() - feet.getZ();
        int dy = goal.getY() - feet.getY();

        Direction dir;
        if (dx == 0 && dz == 0) {
            dir = mc.player.getHorizontalFacing();
        } else if (Math.abs(dx) >= Math.abs(dz)) {
            dir = dx > 0 ? Direction.EAST : Direction.WEST;
        } else {
            dir = dz > 0 ? Direction.SOUTH : Direction.NORTH;
        }
        int dyStep = dy > 2 ? 1 : (dy < -2 ? -1 : 0);

        BlockPos ahead = feet.offset(dir);
        BlockPos newFeet = ahead.up(dyStep);
        List<BlockPos> cells = new ArrayList<>(3);
        if (dyStep == 1) {
            cells.add(feet.up(2));
            cells.add(newFeet);
            cells.add(newFeet.up());
        } else if (dyStep == 0) {
            cells.add(newFeet);
            cells.add(newFeet.up());
        } else {
            cells.add(ahead.up());
            cells.add(ahead);
            cells.add(newFeet);
        }

        // 1) clear whatever is in the way (nearest first)
        for (BlockPos cell : cells) {
            if (isLava(mc, cell)) {
                return false;
            }
            if (!isPassable(mc, cell)) {
                releaseMovement();
                return mineBlock(mc, cell);
            }
        }

        // 2) make sure the step is safe
        if (safeMode.get()) {
            BlockPos floor = newFeet.down();
            if (isLava(mc, floor) || lavaNear(mc, newFeet, 1) || lavaNear(mc, newFeet.up(), 1)) {
                return false;
            }
            if (!isStandable(mc, floor)) {
                BlockPos floor2 = floor.down();
                if (isLava(mc, floor2) || !isStandable(mc, floor2)) {
                    return false; // would be a drop of 2+ blocks
                }
            }
        }

        // 3) walk
        Vec3d stepCenter = Vec3d.ofBottomCenter(newFeet);
        RotationUtils.Rotation rot = RotationUtils.getRotationTo(
                mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(),
                stepCenter.x, mc.player.getEyeY(), stepCenter.z
        );
        float speed = turnSpeed.getFloat();
        float yaw = RotationUtils.smoothAngle(mc.player.getYaw(), rot.yaw(), speed);
        mc.player.setYaw(yaw);
        mc.player.setPitch(RotationUtils.smoothAngle(mc.player.getPitch(), 15.0f, speed));

        boolean facing = Math.abs(RotationUtils.angleDifference(yaw, rot.yaw())) < 25.0f;
        mc.options.forwardKey.setPressed(facing);
        if (dyStep == 1 && facing && mc.player.isOnGround()) {
            mc.player.jump();
        }
        workedThisTick = true;
        return true;
    }

    /** Breaks one block (tool swap + look at it). Returns false if breaking it is not allowed/safe. */
    private boolean mineBlock(MinecraftClient mc, BlockPos pos) {
        BlockState bs = mc.world.getBlockState(pos);
        if (bs.isAir()) {
            return true;
        }
        if (bs.getHardness(mc.world, pos) < 0.0f) {
            return false; // bedrock etc.
        }
        if (isLava(mc, pos) || (safeMode.get() && lavaNear(mc, pos, 1))) {
            return false;
        }
        int slot = findPickaxeSlot(mc, bs);
        if (bs.getBlock() == Blocks.ANCIENT_DEBRIS && slot == -1) {
            stopWith("No usable diamond/netherite pickaxe left in the hotbar.");
            return true;
        }
        if (slot != -1 && mc.player.getInventory().getSelectedSlot() != slot) {
            mc.player.getInventory().setSelectedSlot(slot);
        }

        Vec3d eye = mc.player.getEyePos();
        Vec3d center = Vec3d.ofCenter(pos);
        RotationUtils.Rotation rot = RotationUtils.getRotationTo(eye.x, eye.y, eye.z, center.x, center.y, center.z);
        float speed = turnSpeed.getFloat();
        mc.player.setYaw(RotationUtils.smoothAngle(mc.player.getYaw(), rot.yaw(), speed));
        mc.player.setPitch(RotationUtils.smoothAngle(mc.player.getPitch(), rot.pitch(), speed));

        Direction face = Direction.getFacing(eye.x - center.x, eye.y - center.y, eye.z - center.z);
        mc.interactionManager.updateBlockBreakingProgress(pos, face);
        mc.player.swingHand(Hand.MAIN_HAND);
        workedThisTick = true;
        return true;
    }

    // ---- tools -------------------------------------------------------------------------------

    /** Best hotbar tool for {@code state} (suitable + enough durability), or -1 if none. */
    private int findPickaxeSlot(MinecraftClient mc, BlockState state) {
        int best = -1;
        float bestSpeed = 0.0f;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (state.isToolRequired() && !stack.isSuitableFor(state)) {
                continue;
            }
            if (stack.isDamageable() && stack.getMaxDamage() - stack.getDamage() <= minDurability.getInt()) {
                continue;
            }
            float speed = stack.getMiningSpeedMultiplier(state);
            if (speed > bestSpeed) {
                bestSpeed = speed;
                best = i;
            }
        }
        return best;
    }

    // ---- world checks ------------------------------------------------------------------------

    private boolean isLava(MinecraftClient mc, BlockPos pos) {
        return mc.world.getFluidState(pos).isIn(FluidTags.LAVA);
    }

    /** True if {@code pos} or any block within {@code radius} (cube) is lava. */
    private boolean lavaNear(MinecraftClient mc, BlockPos pos, int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    if (isLava(mc, pos.add(x, y, z))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean isPassable(MinecraftClient mc, BlockPos pos) {
        BlockState bs = mc.world.getBlockState(pos);
        return bs.getCollisionShape(mc.world, pos).isEmpty();
    }

    private boolean isStandable(MinecraftClient mc, BlockPos pos) {
        BlockState bs = mc.world.getBlockState(pos);
        return bs.isSideSolidFullSquare(mc.world, pos, Direction.UP);
    }

    // ---- debris scanning ---------------------------------------------------------------------

    private void scanChunks(MinecraftClient mc) {
        ChunkPos center = mc.player.getChunkPos();
        int r = (int) Math.ceil(searchRadius.get() / 16.0) + 1;

        if (++evictTimer >= 40) {
            evictTimer = 0;
            debrisByChunk.keySet().removeIf(key -> farFrom(key, center, r));
            scannedChunks.removeIf(key -> farFrom(key, center, r));
        }

        int budget = 2;
        for (int dx = -r; dx <= r && budget > 0; dx++) {
            for (int dz = -r; dz <= r && budget > 0; dz++) {
                int cx = center.x + dx;
                int cz = center.z + dz;
                long key = ChunkPos.toLong(cx, cz);
                if (scannedChunks.contains(key)) {
                    continue;
                }
                WorldChunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                scannedChunks.add(key);
                budget--;
                List<BlockPos> found = scanChunk(chunk, cx, cz);
                if (!found.isEmpty()) {
                    debrisByChunk.put(key, found);
                }
            }
        }
    }

    private static boolean farFrom(long key, ChunkPos center, int r) {
        ChunkPos p = new ChunkPos(key);
        return Math.abs(p.x - center.x) > r + 2 || Math.abs(p.z - center.z) > r + 2;
    }

    private List<BlockPos> scanChunk(WorldChunk chunk, int cx, int cz) {
        List<BlockPos> out = new ArrayList<>();
        ChunkSection[] sections = chunk.getSectionArray();
        int bottomY = chunk.getBottomY();
        int lo = minY.getInt();
        int hi = maxY.getInt();

        for (int sIdx = 0; sIdx < sections.length; sIdx++) {
            ChunkSection section = sections[sIdx];
            if (section == null || section.isEmpty()) {
                continue;
            }
            int baseY = bottomY + (sIdx << 4);
            if (baseY + 15 < lo || baseY > hi) {
                continue;
            }
            for (int y = 0; y < 16; y++) {
                int worldY = baseY + y;
                if (worldY < lo || worldY > hi) {
                    continue;
                }
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        if (section.getBlockState(x, y, z).isOf(Blocks.ANCIENT_DEBRIS)) {
                            out.add(new BlockPos(cx * 16 + x, worldY, cz * 16 + z));
                        }
                    }
                }
            }
        }
        return out;
    }

    private BlockPos pickTarget(MinecraftClient mc) {
        double maxSq = searchRadius.get() * searchRadius.get();
        BlockPos best = null;
        double bestSq = Double.MAX_VALUE;
        for (List<BlockPos> list : debrisByChunk.values()) {
            for (BlockPos pos : list) {
                if (unreachable.contains(pos)) {
                    continue;
                }
                double d = mc.player.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                if (d > maxSq || d >= bestSq) {
                    continue;
                }
                if (mc.world.getBlockState(pos).getBlock() != Blocks.ANCIENT_DEBRIS) {
                    continue;
                }
                best = pos;
                bestSq = d;
            }
        }
        return best;
    }

    private void removeKnown(BlockPos pos) {
        for (List<BlockPos> list : debrisByChunk.values()) {
            list.remove(pos);
        }
    }

    // ---- housekeeping ------------------------------------------------------------------------

    private void stopWith(String reason) {
        if (chatAlert.get()) {
            ChatUtils.warn(reason);
        }
        setEnabled(false);
    }

    private void releaseMovement() {
        MinecraftClient mc = getMc();
        if (mc != null && mc.options != null) {
            mc.options.forwardKey.setPressed(false);
        }
    }

    private void releaseControls() {
        MinecraftClient mc = getMc();
        if (mc == null || mc.options == null) {
            return;
        }
        mc.options.forwardKey.setPressed(false);
        if (mc.interactionManager != null) {
            mc.interactionManager.cancelBlockBreaking();
        }
    }

    private void resetScan() {
        scannedChunks.clear();
        debrisByChunk.clear();
    }

    private void resetAll() {
        resetScan();
        unreachable.clear();
        state = State.IDLE;
        target = null;
        collectGoal = null;
        stateTicks = 0;
        stuckTicks = 0;
        lastFeet = null;
    }
}
