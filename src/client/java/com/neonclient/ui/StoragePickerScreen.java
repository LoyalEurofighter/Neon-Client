package com.neonclient.ui;

import com.neonclient.setting.BlockColorSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.block.Block;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Block picker for the storage ESP: a grid of block icons with a search box, an ALL / SELECTED switch, select all /
 * clear all and a color dot on every selected block (click the dot or right-click a block to change its color).
 * CANCEL throws the changes away, DONE saves them.
 */
public class StoragePickerScreen extends Screen {
    private static final String[] DYES = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
            "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};
    private static final int[] PALETTE = {
            0xFFFFAA00, 0xFFF59E0B, 0xFFFF5555, 0xFFFF4444, 0xFFFF66CC, 0xFFC084FC, 0xFF8B5CF6, 0xFF6366F1,
            0xFF38BDF8, 0xFF22D3EE, 0xFF2DD4BF, 0xFF4ADE80, 0xFFA3E635, 0xFFFACC15, 0xFFFB923C, 0xFFF472B6,
            0xFFFFFFFF, 0xFFD1D5DB, 0xFF9CA3AF, 0xFF6B7280, 0xFFE879F9, 0xFFFDA4AF, 0xFF86EFAC, 0xFF7DD3FC};
    private static final int ACCENT = 0xFF3B9BFF;
    private static final int RED = 0xFFFF5566;
    private static final int TEXT = 0xFFF2F5FA;
    private static final int MUTED = 0xFF8A94A6;

    /** What the picker lists. */
    public enum Source { STORAGES, ALL_BLOCKS, ALL_ITEMS }

    private record Entry(String id, String name, ItemStack icon) { }

    private final Screen parent;
    private final BlockColorSetting setting;
    private final Map<String, Integer> working;
    private final List<Entry> entries = new ArrayList<>();
    private String query = "";
    private boolean selectedOnly;
    private int scroll;
    private String colorFor; // id whose palette is open
    private int paletteX;
    private int paletteY;

    // layout (recomputed every frame)
    private int px, py, pw, ph, gridX, gridY, gridW, gridH, cols, pitch;

    public StoragePickerScreen(Screen parent, BlockColorSetting setting) {
        this(parent, setting, Source.STORAGES, "Storages");
    }

    public StoragePickerScreen(Screen parent, BlockColorSetting setting, Source source, String title) {
        super(Text.literal(title));
        this.parent = parent;
        this.setting = setting;
        this.working = new LinkedHashMap<>(setting.get());
        if (source == Source.ALL_BLOCKS) {
            for (Block block : Registries.BLOCK) {
                Identifier id = Registries.BLOCK.getId(block);
                if (block.asItem() == net.minecraft.item.Items.AIR && block != net.minecraft.block.Blocks.AIR
                        && block != net.minecraft.block.Blocks.CAVE_AIR && block != net.minecraft.block.Blocks.VOID_AIR) {
                    // blocks without an item (water, fire, portals ...) still get listed, with a barrier icon
                    entries.add(new Entry(id.toString(), block.getName().getString(),
                            new ItemStack(net.minecraft.item.Items.BARRIER)));
                } else if (block.asItem() != net.minecraft.item.Items.AIR) {
                    entries.add(new Entry(id.toString(), block.getName().getString(), new ItemStack(block.asItem())));
                }
            }
            entries.sort(java.util.Comparator.comparing(e -> e.name));
            return;
        }
        if (source == Source.ALL_ITEMS) {
            for (net.minecraft.item.Item item : Registries.ITEM) {
                if (item == net.minecraft.item.Items.AIR) {
                    continue;
                }
                ItemStack stack = new ItemStack(item);
                entries.add(new Entry(Registries.ITEM.getId(item).toString(), stack.getName().getString(), stack));
            }
            entries.sort(java.util.Comparator.comparing(e -> e.name));
            return;
        }
        List<String> ids = new ArrayList<>();
        for (String s : new String[]{"chest", "trapped_chest", "ender_chest", "copper_chest", "exposed_copper_chest",
                "weathered_copper_chest", "oxidized_copper_chest", "waxed_copper_chest", "waxed_exposed_copper_chest",
                "waxed_weathered_copper_chest", "waxed_oxidized_copper_chest", "barrel", "shulker_box"}) {
            ids.add(s);
        }
        for (String d : DYES) {
            ids.add(d + "_shulker_box");
        }
        for (String s : new String[]{"furnace", "blast_furnace", "smoker", "spawner", "trial_spawner", "vault",
                "enchanting_table", "brewing_stand", "hopper", "dropper", "dispenser", "crafter", "decorated_pot",
                "jukebox", "lectern", "chiseled_bookshelf", "beacon", "bell", "conduit"}) {
            ids.add(s);
        }
        for (String s : ids) {
            Identifier id = Identifier.of("minecraft", s);
            if (!Registries.BLOCK.containsId(id)) {
                continue;
            }
            Block block = Registries.BLOCK.get(id);
            entries.add(new Entry(id.toString(), block.getName().getString(), new ItemStack(block.asItem())));
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private List<Entry> visible() {
        String q = query.toLowerCase(Locale.ROOT).trim();
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries) {
            if (selectedOnly && !working.containsKey(e.id)) {
                continue;
            }
            if (!q.isEmpty() && !e.name.toLowerCase(Locale.ROOT).contains(q) && !e.id.contains(q)) {
                continue;
            }
            out.add(e);
        }
        return out;
    }

    private void layout() {
        pw = Math.min(470, width - 16);
        ph = Math.min(340, height - 16);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        gridX = px + 14;
        gridY = py + 64;
        gridW = pw - 28;
        gridH = ph - 64 - 34;
        pitch = 43;
        cols = Math.max(4, gridW / pitch);
    }

    private int defaultColor(String id) {
        if (id.contains("shulker")) return 0xFFFF66CC;
        if (id.contains("spawner")) return 0xFFFF4444;
        if (id.contains("ender")) return 0xFFC084FC;
        if (id.contains("hopper")) return 0xFF38BDF8;
        if (id.contains("chest") || id.contains("barrel")) return 0xFFFFAA00;
        return 0xFF4ADE80;
    }

    private int rows(int count) {
        return (count + cols - 1) / cols;
    }

    private int maxScroll(int count) {
        return Math.max(0, rows(count) * 52 - gridH + 4);
    }

    private void text(DrawContext ctx, String s, int x, int y, int color) {
        ctx.drawTextWithShadow(textRenderer, s, x, y, color);
    }

    private void centered(DrawContext ctx, String s, int cx, int y, int color) {
        ctx.drawTextWithShadow(textRenderer, s, cx - textRenderer.getWidth(s) / 2, y, color);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        layout();
        ctx.fill(0, 0, width, height, 0x99060A10);
        RenderUtils.fillRoundedRect(ctx, px, py, pw, ph, 8, 0xF0141922);
        RenderUtils.drawBorder(ctx, px, py, pw, ph, 0x33FFFFFF);

        // header
        text(ctx, "CANCEL", px + 14, py + 12, ACCENT);
        centered(ctx, "STORAGES", px + pw / 2, py + 12, TEXT);
        String done = "DONE";
        text(ctx, done, px + pw - 14 - textRenderer.getWidth(done), py + 12, ACCENT);

        // search + tabs
        int sy = py + 30;
        int tabsW = 120;
        int searchW = pw - 28 - tabsW - 8;
        RenderUtils.fillRoundedRect(ctx, px + 14, sy, searchW, 20, 6, 0xFF1F2632);
        String shown = query.isEmpty() ? "Search" : query + (System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "");
        text(ctx, shown, px + 22, sy + 6, query.isEmpty() ? MUTED : TEXT);
        int tabX = px + 14 + searchW + 8;
        RenderUtils.fillRoundedRect(ctx, tabX, sy, tabsW, 20, 6, 0xFF1F2632);
        int half = tabsW / 2;
        RenderUtils.fillRoundedRect(ctx, tabX + (selectedOnly ? half : 0) + 2, sy + 2, half - 4, 16, 5, 0xFF3A4456);
        centered(ctx, "All", tabX + half / 2, sy + 6, TEXT);
        centered(ctx, "Selected (" + working.size() + ")", tabX + half + half / 2, sy + 6, TEXT);

        // grid
        List<Entry> list = visible();
        scroll = Math.max(0, Math.min(scroll, maxScroll(list.size())));
        ctx.enableScissor(gridX, gridY, gridX + gridW, gridY + gridH);
        for (int i = 0; i < list.size(); i++) {
            Entry e = list.get(i);
            int cx = gridX + (i % cols) * pitch + (gridW - cols * pitch) / 2;
            int cy = gridY + (i / cols) * 52 - scroll;
            if (cy + 50 < gridY || cy > gridY + gridH) {
                continue;
            }
            boolean sel = working.containsKey(e.id);
            boolean hover = in(mouseX, mouseY, cx, cy, 34, 34) && in(mouseX, mouseY, gridX, gridY, gridW, gridH);
            int bg = sel ? 0xFF22402F : hover ? 0xFF2A3342 : 0xFF222A37;
            RenderUtils.fillRoundedRect(ctx, cx + 3, cy, 34, 34, 7, bg);
            ctx.drawItem(e.icon, cx + 12, cy + 9);
            if (sel) {
                int c = working.get(e.id);
                RenderUtils.fillRoundedRect(ctx, cx + 28, cy - 1, 10, 10, 5, 0xFFFFFFFF);
                RenderUtils.fillRoundedRect(ctx, cx + 29, cy, 8, 8, 4, c);
            }
            drawLabel(ctx, e.name, cx + 20, cy + 37, sel ? TEXT : MUTED);
        }
        ctx.disableScissor();
        if (list.isEmpty()) {
            centered(ctx, "Nothing found", px + pw / 2, gridY + 30, MUTED);
        }

        // footer
        int fy = py + ph - 24;
        text(ctx, "CLEAR ALL", px + 14, fy + 4, RED);
        String sa = "SELECT ALL";
        text(ctx, sa, px + pw - 14 - textRenderer.getWidth(sa), fy + 4, ACCENT);
        centered(ctx, working.size() + " selected", px + pw / 2, fy - 1, TEXT);
        centered(ctx, "Click a dot or right-click a block to change its color", px + pw / 2, fy + 9, MUTED);

        // color palette popup
        if (colorFor != null) {
            int cw = 8 * 18 + 10;
            int chh = 3 * 18 + 10;
            paletteX = Math.max(px + 4, Math.min(paletteX, px + pw - cw - 4));
            paletteY = Math.max(py + 4, Math.min(paletteY, py + ph - chh - 4));
            RenderUtils.fillRoundedRect(ctx, paletteX, paletteY, cw, chh, 7, 0xFA0C1118);
            RenderUtils.drawBorder(ctx, paletteX, paletteY, cw, chh, 0x44FFFFFF);
            for (int i = 0; i < PALETTE.length; i++) {
                int sx = paletteX + 6 + (i % 8) * 18;
                int syy = paletteY + 6 + (i / 8) * 18;
                RenderUtils.fillRoundedRect(ctx, sx, syy, 14, 14, 5, PALETTE[i]);
                if (working.get(colorFor) != null && (working.get(colorFor) & 0xFFFFFF) == (PALETTE[i] & 0xFFFFFF)) {
                    RenderUtils.drawBorder(ctx, sx - 1, syy - 1, 16, 16, 0xFFFFFFFF);
                }
            }
        }
    }

    /** Small two-line label under a tile. */
    private void drawLabel(DrawContext ctx, String name, int cx, int y, int color) {
        float s = 0.62f;
        int maxW = (int) (40 / s);
        String l1 = name;
        String l2 = "";
        if (textRenderer.getWidth(name) > maxW) {
            String[] words = name.split(" ");
            StringBuilder a = new StringBuilder();
            int i = 0;
            while (i < words.length && textRenderer.getWidth((a.length() == 0 ? "" : a + " ") + words[i]) <= maxW) {
                a.append(a.length() == 0 ? "" : " ").append(words[i]);
                i++;
            }
            if (a.length() == 0) {
                a.append(words[0]);
                i = 1;
            }
            l1 = a.toString();
            StringBuilder b = new StringBuilder();
            for (; i < words.length; i++) {
                b.append(b.length() == 0 ? "" : " ").append(words[i]);
            }
            l2 = b.toString();
            while (l2.length() > 1 && textRenderer.getWidth(l2) > maxW) {
                l2 = l2.substring(0, l2.length() - 1);
            }
        }
        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(cx, y);
        m.scale(s, s);
        ctx.drawTextWithShadow(textRenderer, l1, -textRenderer.getWidth(l1) / 2, 0, color);
        if (!l2.isEmpty()) {
            ctx.drawTextWithShadow(textRenderer, l2, -textRenderer.getWidth(l2) / 2, 10, color);
        }
        m.popMatrix();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        layout();
        double mx = click.x();
        double my = click.y();
        int button = click.button();

        if (colorFor != null) {
            int cw = 8 * 18 + 10;
            int chh = 3 * 18 + 10;
            if (in(mx, my, paletteX, paletteY, cw, chh)) {
                for (int i = 0; i < PALETTE.length; i++) {
                    int sx = paletteX + 6 + (i % 8) * 18;
                    int syy = paletteY + 6 + (i / 8) * 18;
                    if (in(mx, my, sx, syy, 14, 14)) {
                        working.put(colorFor, PALETTE[i]);
                        colorFor = null;
                        return true;
                    }
                }
                return true;
            }
            colorFor = null;
            return true;
        }

        if (button != 0 && button != 1) {
            return super.mouseClicked(click, doubled);
        }
        // header
        if (button == 0 && in(mx, my, px + 10, py + 8, 50, 16)) {
            close();
            return true;
        }
        if (button == 0 && in(mx, my, px + pw - 60, py + 8, 52, 16)) {
            setting.set(new LinkedHashMap<>(working));
            close();
            return true;
        }
        // tabs
        int sy = py + 30;
        int tabsW = 120;
        int searchW = pw - 28 - tabsW - 8;
        int tabX = px + 14 + searchW + 8;
        if (button == 0 && in(mx, my, tabX, sy, tabsW, 20)) {
            selectedOnly = mx >= tabX + tabsW / 2;
            scroll = 0;
            return true;
        }
        // footer
        int fy = py + ph - 24;
        if (button == 0 && in(mx, my, px + 10, fy, 70, 16)) {
            working.clear();
            return true;
        }
        if (button == 0 && in(mx, my, px + pw - 84, fy, 76, 16)) {
            for (Entry e : visible()) {
                working.putIfAbsent(e.id, defaultColor(e.id));
            }
            return true;
        }
        // grid
        if (in(mx, my, gridX, gridY, gridW, gridH)) {
            List<Entry> list = visible();
            for (int i = 0; i < list.size(); i++) {
                Entry e = list.get(i);
                int cx = gridX + (i % cols) * pitch + (gridW - cols * pitch) / 2;
                int cy = gridY + (i / cols) * 52 - scroll;
                if (!in(mx, my, cx + 3, cy, 34, 34) && !in(mx, my, cx + 28, cy - 1, 10, 10)) {
                    continue;
                }
                boolean sel = working.containsKey(e.id);
                boolean onDot = sel && in(mx, my, cx + 28, cy - 1, 10, 10);
                if (button == 1 || onDot) {
                    working.putIfAbsent(e.id, defaultColor(e.id));
                    colorFor = e.id;
                    paletteX = cx - 60;
                    paletteY = cy + 36;
                } else if (sel) {
                    working.remove(e.id);
                } else {
                    working.put(e.id, defaultColor(e.id));
                }
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll -= (int) (verticalAmount * 26);
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (colorFor != null) {
                colorFor = null;
            } else {
                close();
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            setting.set(new LinkedHashMap<>(working));
            close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) {
            query = query.substring(0, query.length() - 1);
            scroll = 0;
            return true;
        }
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (query.length() < 24) {
            query += input.asString();
            scroll = 0;
        }
        return true;
    }

    @Override
    public void close() {
        if (client != null) {
            client.setScreen(parent);
        }
    }
}
