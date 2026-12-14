package com.neonclient.module.impl.misc;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.StringSetting;
import com.neonclient.util.ChatUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;

import java.util.Locale;

/**
 * Automatically switches Neon Client profiles when joining localhost (Anticheat Lab),
 * public multiplayer servers (Legit), or singleplayer worlds (SMP).
 */
public class AutoProfileModule extends Module {
    private final StringSetting localhostProfile = addSetting(
            new StringSetting("LocalhostProfile", "Profile to load on localhost / 127.0.0.1", "Anticheat-Lab", 40)
    );
    private final StringSetting publicProfile = addSetting(
            new StringSetting("PublicProfile", "Profile to load on public multiplayer servers", "Legit", 40)
    );
    private final StringSetting singleplayerProfile = addSetting(
            new StringSetting("SingleplayerProfile", "Profile to load in singleplayer worlds", "SMP", 40)
    );

    private String lastAppliedKey = "";

    public AutoProfileModule() {
        super("AutoProfile", "Automatically switches Neon Client profiles per server type", Category.MISC);
        setDrawn(false);
    }

    @Override
    protected void onDisconnect() {
        lastAppliedKey = "";
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        MinecraftClient mc = getMc();
        NeonClient neon = NeonClient.getInstance();
        if (mc == null || neon == null || event.getWorld() == null) {
            return;
        }
        ServerInfo server = mc.getCurrentServerEntry();
        String key;
        String targetProfile;
        if (server != null && server.address != null && !server.address.isBlank()) {
            String addr = server.address.trim().toLowerCase(Locale.ROOT);
            key = "mp:" + addr;
            boolean isLocal = addr.startsWith("localhost") || addr.startsWith("127.0.0.1") || addr.startsWith("[::1]");
            targetProfile = isLocal ? localhostProfile.get() : publicProfile.get();
        } else {
            key = "sp";
            targetProfile = singleplayerProfile.get();
        }

        if (key.equals(lastAppliedKey) || targetProfile == null || targetProfile.isBlank()) {
            return;
        }
        lastAppliedKey = key;

        if (!targetProfile.equalsIgnoreCase(neon.getConfigManager().getActiveProfile())
                && neon.getConfigManager().loadProfile(targetProfile)) {
            ChatUtils.info("AutoProfile loaded '" + targetProfile + "'.");
        }
    }
}
