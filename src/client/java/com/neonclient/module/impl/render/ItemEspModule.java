package com.neonclient.module.impl.render;

import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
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
    private final StringSetting filter = addSetting(new StringSetting(
            "Items", "Item names to highlight, comma separated (part of the id is enough). Empty = every item",
            "diamond,netherite,ancient_debris,elytra,totem,shulker,enchanted_golden_apple,mace,trident", 160));
    private final ColorSetting color = addSetting(new ColorSetting("Color", "Box color", 0xFFFFD34D));
    private final BooleanSetting tracers = addSetting(new BooleanSetting("Tracers", "Draw a line to each item", true));
    private final BooleanSetting labels = addSetting(new BooleanSetting("Labels", "Show the item name and count", true));
    private final NumberSetting range = addSetting(
            new NumberSetting("Range", "Only items within this many blocks", 64.0, 8.0, 256.0, 4.0)
    );

    public ItemEspModule() {
        super("ItemESP", "Highlights selected dropped items", Category.RENDER);
    }

    private boolean matches(ItemStack stack) {
        String id = Registries.ITEM.getId(stack.getItem()).getPath();
        String f = filter.get().toLowerCase(Locale.ROOT).trim();
        if (f.isEmpty()) {
            return true;
        }
        for (String part : f.split("[,;\\s]+")) {
            if (!part.isEmpty() && id.contains(part)) {
                return true;
            }
        }
        return false;
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        float delta = event.getTickDelta();
        double max = range.get();
        int c = color.get();
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof ItemEntity item) || mc.player.distanceTo(e) > max || !matches(item.getStack())) {
                continue;
            }
            Vec3d p = e.getLerpedPos(delta);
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
        int c = color.get();
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof ItemEntity item) || mc.player.distanceTo(e) > max || !matches(item.getStack())) {
                continue;
            }
            Vec3d p = e.getLerpedPos(delta);
            ItemStack s = item.getStack();
            String name = s.getName().getString() + (s.getCount() > 1 ? " x" + s.getCount() : "");
            WorldDraw.tag(event.getContext(), mc, p.x, p.y + 0.8, p.z, name, c, mc.player.distanceTo(e));
        }
    }
}
