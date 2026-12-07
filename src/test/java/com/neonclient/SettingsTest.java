package com.neonclient;

import com.neonclient.setting.BlockListSetting;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.NumberSetting;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SettingsTest {
    enum Mode { ALPHA, BETA, GAMMA }

    @Test
    void numberSettingClampsAndSteps() {
        NumberSetting setting = new NumberSetting("Range", "Attack reach", 3.0, 1.0, 6.0, 0.25);

        setting.set(10.0);
        assertEquals(6.0, setting.get(), 1e-6);

        setting.set(-5.0);
        assertEquals(1.0, setting.get(), 1e-6);

        setting.set(3.38);
        assertEquals(3.5, setting.get(), 1e-6);

        assertTrue(setting.parseAndSet("4.25"));
        assertEquals(4.25, setting.get(), 1e-6);
        assertFalse(setting.parseAndSet("not-a-number"));
    }

    @Test
    void visibilityAndOnChangedHooksWork() {
        BooleanSetting master = new BooleanSetting("Enabled", "", false);
        NumberSetting child = new NumberSetting("Delay", "", 2.0, 0.0, 10.0, 1.0);
        child.visibleWhen(master::get);

        AtomicInteger changes = new AtomicInteger();
        child.onChanged(v -> changes.incrementAndGet());

        assertFalse(child.isVisible());
        master.toggle();
        assertTrue(child.isVisible());

        child.set(2.0); // unchanged
        assertEquals(0, changes.get());
        child.set(5.0);
        assertEquals(1, changes.get());
    }

    @Test
    void enumColorAndBlockListSettings() {
        EnumSetting<Mode> mode = new EnumSetting<>("Mode", "", Mode.ALPHA);
        mode.cycle();
        assertEquals(Mode.BETA, mode.get());
        assertTrue(mode.parseAndSet("gamma"));
        assertEquals(Mode.GAMMA, mode.get());

        ColorSetting color = new ColorSetting("Color", "", 0xFF00FF00);
        assertTrue(color.parseAndSet("#112233"));
        assertEquals(0xFF112233, color.get());
        assertTrue(color.parseAndSet("#80AABBCC"));
        assertEquals(0x80AABBCC, color.get());

        BlockListSetting blocks = new BlockListSetting("Blocks", "", "diamond_ore");
        assertTrue(blocks.contains("minecraft:diamond_ore"));
        blocks.add("ancient_debris");
        assertTrue(blocks.contains("ancient_debris"));
        blocks.remove("minecraft:diamond_ore");
        assertFalse(blocks.contains("diamond_ore"));
    }
}
