package com.neonclient.command;

import com.neonclient.config.ConfigManager;
import com.neonclient.event.EventBus;
import com.neonclient.event.events.ChatSuggestEvent;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.ModuleManager;
import com.neonclient.setting.BooleanSetting;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CommandAutocompleteTest {
    static final class SampleModule extends Module {
        SampleModule() {
            super("ShulkerPeek", "Sample", Category.RENDER);
            addSetting(new BooleanSetting("ShowEmpty", "", false));
            addSetting(new BooleanSetting("HideVanilla", "", true));
        }
    }

    @Test
    void suggestsCommandsModulesAndSettings(@TempDir Path tempDir) {
        EventBus bus = new EventBus();
        ModuleManager modules = new ModuleManager(bus);
        modules.register(new SampleModule());
        FriendManager friends = new FriendManager();
        ConfigManager config = new ConfigManager(tempDir, modules, friends);
        CommandManager commands = new CommandManager(modules, config, friends);
        bus.subscribe(commands);

        try {
            // Command name completion
            ChatSuggestEvent cmdEvent = new ChatSuggestEvent(".to", 3);
            bus.post(cmdEvent);
            assertEquals(1, cmdEvent.getReplaceStart());
            assertTrue(cmdEvent.getSuggestions().contains("toggle"));

            // Module name completion
            ChatSuggestEvent modEvent = new ChatSuggestEvent(".toggle Sh", 10);
            bus.post(modEvent);
            assertEquals(8, modEvent.getReplaceStart());
            assertTrue(modEvent.getSuggestions().contains("ShulkerPeek"));

            // Setting name completion
            ChatSuggestEvent setEvent = new ChatSuggestEvent(".set ShulkerPeek Show", 21);
            bus.post(setEvent);
            assertEquals(17, setEvent.getReplaceStart());
            assertTrue(setEvent.getSuggestions().contains("ShowEmpty"));
            assertFalse(setEvent.getSuggestions().contains("HideVanilla"));
        } finally {
            config.shutdown();
        }
    }
}
