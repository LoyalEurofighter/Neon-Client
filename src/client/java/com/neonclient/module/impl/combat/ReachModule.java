package com.neonclient.module.impl.combat;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;

/**
 * Tier 4 Combat module: modifies {@link EntityAttributes#ENTITY_INTERACTION_RANGE}
 * and {@link EntityAttributes#BLOCK_INTERACTION_RANGE} cleanly and restores defaults on disable.
 */
public class ReachModule extends Module {
    private static final double DEFAULT_ENTITY_REACH = 3.0;
    private static final double DEFAULT_BLOCK_REACH = 4.5;

    private final NumberSetting entityReach = addSetting(
            new NumberSetting("EntityReach", "Entity interaction range in blocks", 3.5, 3.0, 6.0, 0.1)
    );
    private final NumberSetting blockReach = addSetting(
            new NumberSetting("BlockReach", "Block interaction range in blocks", 5.0, 4.5, 7.0, 0.1)
    );

    public ReachModule() {
        super("Reach", "Adjusts entity and block interaction range attributes", Category.COMBAT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        applyAttributes(entityReach.get(), blockReach.get());
    }

    @Override
    protected void onDisable() {
        applyAttributes(DEFAULT_ENTITY_REACH, DEFAULT_BLOCK_REACH);
    }

    private void applyAttributes(double entityRange, double blockRange) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        EntityAttributeInstance entityAttr = mc.player.getAttributeInstance(EntityAttributes.ENTITY_INTERACTION_RANGE);
        if (entityAttr != null) {
            entityAttr.setBaseValue(entityRange);
        }
        EntityAttributeInstance blockAttr = mc.player.getAttributeInstance(EntityAttributes.BLOCK_INTERACTION_RANGE);
        if (blockAttr != null) {
            blockAttr.setBaseValue(blockRange);
        }
    }

    @Override
    public String getHudSuffix() {
        return String.format("%.1f", entityReach.get());
    }
}
