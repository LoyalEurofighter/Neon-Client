package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Tier 1 Render module: Sodium & Iris-compatible entity outline ESP
 * with per-category colors and {@link FriendManager} integration.
 */
public class EspModule extends Module {
    private final BooleanSetting players = addSetting(
            new BooleanSetting("Players", "Highlight other players", true)
    );
    private final BooleanSetting hostiles = addSetting(
            new BooleanSetting("Hostiles", "Highlight hostile mobs", true)
    );
    private final BooleanSetting passives = addSetting(
            new BooleanSetting("Passives", "Highlight passive mobs", false)
    );
    private final ColorSetting playerColor = addSetting(
            new ColorSetting("PlayerColor", "Outline color for players", 0xFF00E5FF)
    );
    private final ColorSetting friendColor = addSetting(
            new ColorSetting("FriendColor", "Outline color for friends", 0xFF00FF88)
    );
    private final ColorSetting hostileColor = addSetting(
            new ColorSetting("HostileColor", "Outline color for hostile mobs", 0xFFFF4444)
    );
    private final ColorSetting passiveColor = addSetting(
            new ColorSetting("PassiveColor", "Outline color for passive mobs", 0xFF88FF88)
    );

    public EspModule() {
        super("ESP", "Highlights entities through walls with Sodium-safe outlines", Category.RENDER);
    }

    public boolean shouldOutline(Entity entity) {
        if (!isEnabled() || entity == null) {
            return false;
        }
        MinecraftClient mc = getMc();
        if (mc != null && entity == mc.player) {
            return false;
        }
        if (entity instanceof PlayerEntity) {
            return players.get();
        }
        if (entity instanceof HostileEntity) {
            return hostiles.get();
        }
        if (entity instanceof PassiveEntity) {
            return passives.get();
        }
        return false;
    }

    /**
     * Returns the RGB color (24-bit, matching {@link Entity#getTeamColorValue()}) for the entity,
     * or {@code -1} if this entity is not styled by ESP.
     */
    public int getOutlineColorRgb(Entity entity) {
        if (!shouldOutline(entity)) {
            return -1;
        }
        if (entity instanceof PlayerEntity player) {
            NeonClient client = NeonClient.getInstance();
            FriendManager friends = client != null ? client.getFriendManager() : null;
            if (friends != null && friends.isFriend(player.getGameProfile().name())) {
                return friendColor.get() & 0xFFFFFF;
            }
            return playerColor.get() & 0xFFFFFF;
        }
        if (entity instanceof HostileEntity) {
            return hostileColor.get() & 0xFFFFFF;
        }
        if (entity instanceof PassiveEntity) {
            return passiveColor.get() & 0xFFFFFF;
        }
        return -1;
    }
}
