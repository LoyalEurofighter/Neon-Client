package com.neonclient;

import com.neonclient.config.ConfigManager;
import com.neonclient.event.EventBus;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.ModuleManager;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.setting.NumberSetting;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConfigManagerTest {
    static final class TestModule extends Module {
        final BooleanSetting flag = addSetting(new BooleanSetting("Flag", "", false));
        final NumberSetting speed = addSetting(new NumberSetting("Speed", "", 1.0, 0.5, 5.0, 0.5));

        TestModule() {
            super("TestMod", "Test module", Category.MISC);
        }
    }

    @Test
    void savesLoadsAndRecoversFromBackup(@TempDir Path tempDir) throws Exception {
        EventBus bus = new EventBus();
        ModuleManager modules = new ModuleManager(bus);
        TestModule mod = modules.register(new TestModule());
        FriendManager friends = new FriendManager();
        ConfigManager config = new ConfigManager(tempDir, modules, friends);

        try {
            mod.setEnabled(true);
            mod.setDrawn(false);
            mod.setKeybind(KeybindSetting.Keybind.key(82, KeybindSetting.BindMode.HOLD));
            mod.flag.set(true);
            mod.speed.set(3.5);
            friends.add("Alex");

            // Save twice so .bak is created on the second save
            assertTrue(config.saveProfile("anticheat-lab"));
            assertTrue(config.saveProfile("anticheat-lab"));
            assertEquals(List.of("anticheat-lab"), config.listProfiles());

            // Corrupt primary file
            Path profileFile = config.getProfilePath("anticheat-lab");
            Files.writeString(profileFile, "{ corrupt json !!!", StandardCharsets.UTF_8);

            // Reset state in memory
            mod.setEnabled(false);
            mod.setDrawn(true);
            mod.setKeybind(KeybindSetting.Keybind.NONE);
            mod.flag.set(false);
            mod.speed.set(1.0);
            friends.clear();

            // Load should automatically recover from .bak
            assertTrue(config.loadProfile("anticheat-lab"));
            assertTrue(mod.isEnabled());
            assertFalse(mod.isDrawn());
            assertEquals(82, mod.getKeybind().code());
            assertEquals(KeybindSetting.BindMode.HOLD, mod.getKeybind().mode());
            assertTrue(mod.flag.get());
            assertEquals(3.5, mod.speed.get(), 1e-6);
            assertTrue(friends.isFriend("alex"));

            assertTrue(config.deleteProfile("anticheat-lab"));
            assertFalse(config.deleteProfile(ConfigManager.DEFAULT_PROFILE));
        } finally {
            config.shutdown();
        }
    }

    @Test
    void seedsStarterProfilesAndPersistsFavorites(@TempDir Path tempDir) {
        EventBus bus = new EventBus();
        ModuleManager modules = new ModuleManager(bus);
        modules.register(new TestModule());
        FriendManager friends = new FriendManager();
        ConfigManager config = new ConfigManager(tempDir, modules, friends);
        try {
            config.seedStarterProfiles();
            List<String> profiles = config.listProfiles();
            assertTrue(profiles.contains("Legit"));
            assertTrue(profiles.contains("SMP"));
            assertTrue(profiles.contains("Mace-PvP"));
            assertTrue(profiles.contains("Anticheat-Lab"));

            assertTrue(config.toggleFavorite("TestMod"));
            assertTrue(config.isFavorite("testmod"));
            assertTrue(config.saveProfile("fav-test"));

            assertFalse(config.toggleFavorite("TestMod"));
            assertFalse(config.isFavorite("TestMod"));

            assertTrue(config.loadProfile("fav-test"));
            assertTrue(config.isFavorite("TestMod"));
        } finally {
            config.shutdown();
        }
    }
}
