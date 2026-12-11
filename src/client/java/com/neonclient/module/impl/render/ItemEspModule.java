package com.neonclient.module.impl.render;

import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BlockColorSetting;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.setting.StringSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

/** Highlights chosen dropped items with a box, an optional tracer and a label. */
public class ItemEspModule extends Module {
    private final BlockColorSetting selection = addSetting(new BlockColorSetting(
            "ItemSelection", "Items that are highlighted, each with its own color", defaultSelection()));
    private final BooleanSetting pickItems = addSetting(
            new BooleanSetting("PickItems", "Click to choose which items are highlighted and their colors (every item)", false)
    );
    private final ColorSetting color = addSetting(new ColorSetting("Color", "Fallback color", 0xFFFFD34D));
    private final BooleanSetting tracers = addSetting(new BooleanSetting("Tracers", "Draw a line to each item", true));
    private final BooleanSetting labels = addSetting(new BooleanSetting("Labels", "Show the item name and count", true));
    private final NumberSetting range = addSetting(
            new NumberSetting("Range", "Only items within this many blocks", 64.0, 8.0, 256.0, 4.0)
    );

    public ItemEspModule() {
        super("ItemESP", "Highlights selected dropped items (pick any item with PickItems)", Category.RENDER);
        selection.visibleWhen(() -> false);
        pickItems.onChanged(val -> {
            if (Boolean.TRUE.equals(val)) {
                MinecraftClient mc = getMc();
                if (mc != null) {
                    mc.setScreen(new com.neonclient.ui.StoragePickerScreen(mc.currentScreen, selection,
                            com.neonclient.ui.StoragePickerScreen.Source.ALL_ITEMS, "Items"));
                }
                pickItems.set(false);
            }
        });
    }

    private static java.util.Map<String, Integer> defaultSelection() {
        java.util.Map<String, Integer> m = new java.util.LinkedHashMap<>();
        for (String id : new String[]{"diamond", "netherite_ingot", "netherite_scrap", "ancient_debris", "elytra",
                "totem_of_undying", "enchanted_golden_apple", "mace", "trident", "shulker_box"}) {
            m.put("minecraft:" + id, 0xFFFFD34D);
        }
        return m;
    }

    private boolean matches(ItemStack stack) {
        return selection.contains(Registries.ITEM.getId(stack.getItem()).toString());
    }

    private int colorFor(ItemStack stack) {
        return selection.colorOf(Registries.ITEM.getId(stack.getItem()).toString(), color.get());
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        float delta = event.getTickDelta();
        double max = range.get();
                for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof ItemEntity item) || mc.player.distanceTo(e) > max || !matches(item.getStack())) {
                continue;
            }
            Vec3d p = e.getLerpedPos(delta);
            int c = colorFor(item.getStack());
            Box b = new Box(p.x - 0.25, p.y, p.z - 0.25, p.x + 0.25, p.y + 0.5, p.z + 0.25);
            WorldDraw.box(b, WorldDraw.alpha(c, WorldDraw.fadeAlpha(mc.player.distanceTo(e))));
            if (tracers.get()) {
                WorldDraw.tracer(mc, false, p.x, p.y + 0.25, p.z, WorldDraw.alpha(c, 200));
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || !labels.get()) {
            return;
        }
        float delta = event.getTickCounter().getTickProgress(true);
        double max = range.get();
                for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof ItemEntity item) || mc.player.distanceTo(e) > max || !matches(item.getStack())) {
                continue;
            }
            Vec3d p = e.getLerpedPos(delta);
            int c = colorFor(item.getStack());
            ItemStack s = item.getStack();
            String name = s.getName().getString() + (s.getCount() > 1 ? " x" + s.getCount() : "");
            WorldDraw.tag(event.getContext(), mc, p.x, p.y + 0.8, p.z, name, c, mc.player.distanceTo(e));
        }
    }
}
