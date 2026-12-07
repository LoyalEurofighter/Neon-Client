package com.neonclient.module.impl.misc;

import com.mojang.authlib.GameProfile;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.entity.Entity;

import java.util.UUID;

/**
 * Tier 0 testing utility: spawns a client-side dummy player in singleplayer
 * for testing ESP, Nametags, and Combat modules without a second account.
 */
public class FakePlayerModule extends Module {
    private static final int FAKE_ENTITY_ID = -133742;

    private final BooleanSetting copyInventory = addSetting(
            new BooleanSetting("CopyInventory", "Copy your current armor and inventory onto the dummy", true)
    );
    private final NumberSetting health = addSetting(
            new NumberSetting("Health", "Health of the spawned dummy player", 20.0, 1.0, 20.0, 1.0)
    );

    private OtherClientPlayerEntity fakePlayer;

    public FakePlayerModule() {
        super("FakePlayer", "Spawns a client-side dummy player for local testing", Category.MISC);
        setAutoDisableOnDisconnect(true);
    }

    @Override
    protected void onEnable() {
        if (!isInGame()) {
            return;
        }
        MinecraftClient mc = getMc();
        removeFakePlayer();

        GameProfile profile = new GameProfile(UUID.randomUUID(), "NeonDummy");
        OtherClientPlayerEntity dummy = new OtherClientPlayerEntity(mc.world, profile);
        dummy.copyPositionAndRotation(mc.player);
        dummy.headYaw = mc.player.headYaw;
        dummy.bodyYaw = mc.player.bodyYaw;
        dummy.setHealth(health.getFloat());
        dummy.setId(FAKE_ENTITY_ID);

        if (copyInventory.get()) {
            dummy.getInventory().clone(mc.player.getInventory());
        }

        mc.world.addEntity(dummy);
        this.fakePlayer = dummy;
    }

    @Override
    protected void onDisable() {
        removeFakePlayer();
    }

    @Override
    protected void onDisconnect() {
        fakePlayer = null;
    }

    private void removeFakePlayer() {
        MinecraftClient mc = getMc();
        if (fakePlayer != null && mc != null && mc.world != null) {
            mc.world.removeEntity(fakePlayer.getId(), Entity.RemovalReason.DISCARDED);
        }
        fakePlayer = null;
    }
}
