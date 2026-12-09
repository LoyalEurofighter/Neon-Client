package com.neonclient.macro;

import com.google.gson.JsonArray;
import com.neonclient.setting.KeybindSetting;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacroManagerTest {

    @Test
    void addRebindRemoveAndJsonRoundTrip() {
        MacroManager manager = new MacroManager();
        KeybindSetting.Keybind rKey = KeybindSetting.Keybind.key(GLFW.GLFW_KEY_R);

        assertTrue(manager.add("refresh", rKey, ".storage refresh"));
        assertEquals(1, manager.getMacros().size());

        MacroManager.Macro found = manager.getByName("REFRESH");
        assertNotNull(found);
        assertEquals(".storage refresh", found.command());
        assertEquals(GLFW.GLFW_KEY_R, found.keybind().code());

        // Rebind to F
        assertTrue(manager.updateKeybind("refresh", KeybindSetting.Keybind.key(GLFW.GLFW_KEY_F)));
        assertEquals(GLFW.GLFW_KEY_F, manager.getByName("refresh").keybind().code());

        // Round-trip through JSON
        JsonArray json = manager.toJson();
        MacroManager restored = new MacroManager();
        restored.fromJson(json);
        assertEquals(1, restored.getMacros().size());
        assertEquals(".storage refresh", restored.getByName("refresh").command());
        assertEquals(GLFW.GLFW_KEY_F, restored.getByName("refresh").keybind().code());

        // Remove
        assertTrue(manager.remove("refresh"));
        assertFalse(manager.remove("refresh"));
        assertNull(manager.getByName("refresh"));
    }
}
