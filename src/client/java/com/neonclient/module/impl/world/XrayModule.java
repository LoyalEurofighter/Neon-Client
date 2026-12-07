package com.neonclient.module.impl.world;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BlockListSetting;
import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/**
 * Tier 5 World module: hides non-whitelisted blocks via {@link com.neonclient.mixin.client.BlockMixin}
 * and reloads world chunks on toggle/list changes.
 *
 * <p>Note: Sodium replaces vanilla's block occlusion cache ({@code BlockOcclusionCache});
 * when testing with Sodium enabled, also pair with Fullbright and test vanilla vs Sodium
 * occlusion behavior.
 */
public class XrayModule extends Module {
    private final BlockListSetting blocks = addSetting(new BlockListSetting(
            "Blocks",
            "Blocks kept visible while Xray is active",
            "minecraft:diamond_ore",
            "minecraft:deepslate_diamond_ore",
            "minecraft:ancient_debris",
            "minecraft:iron_ore",
            "minecraft:deepslate_iron_ore",
            "minecraft:gold_ore",
            "minecraft:deepslate_gold_ore",
            "minecraft:emerald_ore",
            "minecraft:deepslate_emerald_ore",
            "minecraft:redstone_ore",
            "minecraft:deepslate_redstone_ore",
            "minecraft:lapis_ore",
            "minecraft:deepslate_lapis_ore",
            "minecraft:chest",
            "minecraft:spawner"
    ));

    public XrayModule() {
        super("Xray", "Shows only whitelisted ore/utility blocks and reloads chunks", Category.WORLD);
        blocks.onChanged(updated -> {
            if (isEnabled()) {
                reloadChunks();
            }
        });
    }

    public boolean isVisibleBlock(Block block) {
        if (block == null) {
            return false;
        }
        Identifier id = Registries.BLOCK.getId(block);
        return blocks.contains(id.toString());
    }

    @Override
    protected void onEnable() {
        reloadChunks();
    }

    @Override
    protected void onDisable() {
        reloadChunks();
    }

    private void reloadChunks() {
        MinecraftClient mc = getMc();
        if (mc != null && mc.worldRenderer != null) {
            mc.execute(() -> mc.worldRenderer.reload());
        }
    }
}
