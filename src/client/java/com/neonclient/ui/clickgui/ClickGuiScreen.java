package com.neonclient.ui.clickgui;

import com.neonclient.NeonClient;
import com.neonclient.config.ConfigManager;
import com.neonclient.macro.MacroManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.client.ClientSettingsModule;
import com.neonclient.setting.BlockListSetting;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.setting.Setting;
import com.neonclient.setting.StringSetting;
import com.neonclient.ui.hud.HudEditorScreen;
import com.neonclient.util.FuzzySearch;
import com.neonclient.util.KeyNameUtils;
import com.neonclient.util.HsvUtil;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Floating multi-column ClickGUI with translucent dark-slate category panels,
 * uppercase module labels, per-row pill toggle switches, a top-right {@code SEARCH}
 * panel, bottom-center {@code CONFIGS} / {@code HUD} / {@code FRIENDS} / {@code MACROS} controls,
 * and a centered Module Settings modal on right-click.
 */
public class ClickGuiScreen extends Screen {
    private enum ModalType {
        NONE,
        MODULE_SETTINGS,
        CONFIGS,
        FRIENDS,
        MACROS
    }

    // Translucent dark-slate + electric-blue palette matching the target layout
    private static final int PANEL_WIDTH = 112;
    private static final int HEADER_HEIGHT = 17;
    private static final int ROW_HEIGHT = 15;
    private static final int COLLAPSE_BTN_W = 16;
    private static final int SLIDER_ROW_HEIGHT = 24;
    private static final int SETTING_BG = 0x18000000;
    private static final int TEXT_SETTING = 0xFFC3CAD6;
    private static final int PILL_BG = 0xFF1A1C23;
    private static final Set<Module> EXPANDED = new HashSet<>();
    /** Window stacking order: first = bottom, last = top. Holds PanelState objects and SEARCH_WINDOW. */
    private static final Object SEARCH_WINDOW = new Object();
    private static final List<Object> Z_ORDER = new ArrayList<>();
    private Object hoverWindow;
    private static final Set<ColorSetting> COLOR_OPEN = new HashSet<>();
    private static final Map<ColorSetting, float[]> COLOR_HSV = new java.util.HashMap<>();
    private static final int PICKER_BAR_H = 7;
    private static final int PICKER_BAR_GAP = 3;
    private static final int PICKER_HEIGHT = 3 * (PICKER_BAR_H + PICKER_BAR_GAP) + 3;
    private static float layoutScale = -1.0f;
    private static final int MAX_PANEL_BODY_HEIGHT = 600;

    private static final int PANEL_RADIUS = 6;
    private static final int PANEL_PAD = 3;
    /** Empty space after every module (and after its expanded settings). */
    private static final int MODULE_GAP = 3;
    private static final int BG_PANEL = 0xDC0B0C10;
    private static final int BG_HEADER = 0xF2111217;
    private static final int BG_INPUT = 0xE00A0B0F;
    private static final int BG_MODAL = 0xF20D0E13;
    private static final int BG_ROW_HOVER = 0x1AFFFFFF;
    private static final int BORDER_PANEL = 0xFF1C1E26;
    private static final int ACCENT = 0xFF4ADE80;
    private static final int ACCENT_FILL = 0x244ADE80;
    private static final int ACCENT_TEXT_ON = 0xFF86EFAC;
    private static final int TEXT_PRIMARY = 0xFFE8ECF3;
    private static final int TEXT_MUTED = 0xFF7E8798;
    private static final int TOGGLE_OFF_TRACK = 0xFF23252E;
    private static final int TOGGLE_OFF_KNOB = 0xFFE8ECF3;

    private static final int[] COLOR_PRESETS = {
            0xFFFF3344, 0xFF4E7CFF, 0xFF00E5FF, 0xFF22C55E, 0xFFF59E0B, 0xFFA855F7
    };

    private static final Map<Category, PanelState> PANEL_STATES = new EnumMap<>(Category.class);
    private static int searchPanelX = -1;
    private static int searchPanelY = -1;

    private final Screen parent;
    private final long openedAtNanos = System.nanoTime();

    private ModalType activeModal = ModalType.NONE;
    private Module editingModule = null;

    private String searchQuery = "";

    /** Resets all ClickGUI category panel positions, collapse states, and search window layout. */
    public static void resetPanelLayout() {
        PANEL_STATES.clear();
        Z_ORDER.clear();
        searchPanelX = -1;
        searchPanelY = -1;
    }
    private boolean searchFocused = false;
    private String modalInput = "";
    private boolean modalInputFocused = false;

    private PanelState draggingPanel = null;
    private boolean draggingSearch = false;
    private double dragOffsetX;
    private double dragOffsetY;

    private StringSetting editingString;
    private ColorSetting draggingColor;
    private int colorChannel;
    private int colorBarX;
    private int colorBarW;
    private NumberSetting draggingSlider;
    private int sliderX;
    private int sliderWidth;
    private String tooltip;
    private float frozenScale = -1.0f;
    private Module listeningBindModule;
    private KeybindSetting listeningBindSetting;
    private boolean listeningNewMacroBind = false;
    private KeybindSetting.Keybind pendingMacroBind = KeybindSetting.Keybind.NONE;
    private String rebindingMacroName = null;

    public ClickGuiScreen() {
        this(null);
    }

    public ClickGuiScreen(Screen parent) {
        super(Text.literal("Neon-Client"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        frozenScale = -1.0f;
        if (PANEL_STATES.isEmpty() || searchPanelX < 0 || Math.abs(layoutScale - scale()) > 0.001f) {
            layoutDefaultPanels();
        }
    }

    private void layoutDefaultPanels() {
        PANEL_STATES.clear();
        layoutScale = scale();
        Category[] cats = Category.values();
        int totalCols = cats.length + 1; // +1 for SEARCH panel on the right
        int gap = 5;
        int totalW = totalCols * PANEL_WIDTH + (totalCols - 1) * gap;
        int startX = Math.max(8, (vw() - totalW) / 2);
        int startY = 18;

        int x = startX;
        int y = startY;
        for (Category cat : cats) {
            if (x + PANEL_WIDTH > vw() - 6 && x > startX) {
                x = startX;
                y += HEADER_HEIGHT + 190;
            }
            PANEL_STATES.put(cat, new PanelState(cat, x, y));
            x += PANEL_WIDTH + gap;
        }
        if (x + PANEL_WIDTH > vw() - 6) {
            x = startX;
            y += HEADER_HEIGHT + 190;
        }
        searchPanelX = x;
        searchPanelY = y;
        Z_ORDER.clear();
        for (Category cat : cats) {
            PanelState ps = PANEL_STATES.get(cat);
            if (ps != null) {
                Z_ORDER.add(ps);
            }
        }
        Z_ORDER.add(SEARCH_WINDOW);
    }

    private void ensureZOrder() {
        if (Z_ORDER.size() != PANEL_STATES.size() + 1 || !Z_ORDER.contains(SEARCH_WINDOW)
                || !Z_ORDER.containsAll(PANEL_STATES.values())) {
            Z_ORDER.clear();
            Z_ORDER.addAll(PANEL_STATES.values());
            Z_ORDER.add(SEARCH_WINDOW);
        }
    }

    private void bringToFront(Object window) {
        if (window != null && Z_ORDER.remove(window)) {
            Z_ORDER.add(window);
        }
    }

    /** Topmost window under the cursor (scaled GUI coordinates), or null. */
    private Object topWindowAt(double mx, double my) {
        NeonClient neon = NeonClient.getInstance();
        ensureZOrder();
        for (int i = Z_ORDER.size() - 1; i >= 0; i--) {
            Object w = Z_ORDER.get(i);
            if (w == SEARCH_WINDOW) {
                if (RenderUtils.isHovered(mx, my, searchPanelX, searchPanelY, PANEL_WIDTH, searchPanelHeight(neon))) {
                    return w;
                }
            } else if (w instanceof PanelState panel) {
                int h = HEADER_HEIGHT;
                if (!panel.collapsed && neon != null) {
                    h += bodyHeight(panel, buildRows(neon, panel));
                }
                if (RenderUtils.isHovered(mx, my, panel.x, panel.y, PANEL_WIDTH, h)) {
                    return w;
                }
            }
        }
        return null;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private float scale() {
        // While a slider is being dragged the size stays fixed (otherwise the slider would run away
        // from the cursor when GuiSize itself is the slider); the new size applies on release.
        if (frozenScale > 0.0f && draggingSlider != null) {
            return frozenScale;
        }
        NeonClient neon = NeonClient.getInstance();
        ClientSettingsModule settings = neon == null ? null : neon.getModuleManager().get(ClientSettingsModule.class);
        return settings == null ? 1.0f : Math.max(0.25f, settings.getScale());
    }

    private int vw() {
        return Math.max(1, Math.round(this.width / scale()));
    }

    private int vh() {
        return Math.max(1, Math.round(this.height / scale()));
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        float sc = scale();
        if (Math.abs(sc - layoutScale) > 0.001f && draggingSlider == null) {
            layoutDefaultPanels();
        }
        NeonClient neon0 = NeonClient.getInstance();
        ClientSettingsModule settings = neon0 == null ? null : neon0.getModuleManager().get(ClientSettingsModule.class);
        int dimAlpha = Math.round(255.0f * (settings == null ? 0.4f : settings.getBackgroundDim()));
        ctx.fill(0, 0, this.width, this.height, dimAlpha << 24);

        Matrix3x2fStack matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.scale(sc, sc);
        try {
            renderScaled(ctx, (int) Math.floor(mouseX / sc), (int) Math.floor(mouseY / sc));
        } finally {
            matrices.popMatrix();
        }
    }

    private void renderScaled(DrawContext ctx, int mouseX, int mouseY) {
        tooltip = null;

        NeonClient neon = NeonClient.getInstance();
        if (neon == null) return;

        // Render all category dropdown panels side by side
        // Bottom to top: the last window in Z_ORDER is drawn last (on top)
        hoverWindow = activeModal == ModalType.NONE ? topWindowAt(mouseX, mouseY) : null;
        for (Object window : new ArrayList<>(Z_ORDER)) {
            if (window == SEARCH_WINDOW) {
                renderSearchPanel(ctx, mouseX, mouseY);
            } else if (window instanceof PanelState panel) {
                renderCategoryPanel(ctx, neon, panel, mouseX, mouseY);
            }
        }

        // Bottom-center CONFIGS (+ HUD / FRIENDS) bar
        renderBottomBar(ctx, mouseX, mouseY);

        String hint = NeonClient.getOpenGuiKeyName() + " closes this menu  |  change it in Options > Controls > Key Binds > Neon Client";
        ctx.drawTextWithShadow(this.textRenderer, hint, (vw() - this.textRenderer.getWidth(hint)) / 2, vh() - 33, TEXT_MUTED);
        String hint2 = "LEFT CLICK: TOGGLE  |  RIGHT CLICK: SETTINGS  |  MIDDLE CLICK: ADVANCED";
        ctx.drawTextWithShadow(this.textRenderer, hint2, (vw() - this.textRenderer.getWidth(hint2)) / 2, vh() - 43, TEXT_MUTED);

        // Active modal overlay (Module Settings, Configs, Friends, or Macros)
        if (activeModal == ModalType.MODULE_SETTINGS && editingModule != null) {
            renderModuleSettingsModal(ctx, editingModule, mouseX, mouseY);
        } else if (activeModal == ModalType.CONFIGS) {
            renderConfigsModal(ctx, neon, mouseX, mouseY);
        } else if (activeModal == ModalType.FRIENDS) {
            renderFriendsModal(ctx, neon, mouseX, mouseY);
        } else if (activeModal == ModalType.MACROS) {
            renderMacrosModal(ctx, neon, mouseX, mouseY);
        }

        if (tooltip != null && !tooltip.isBlank() && activeModal == ModalType.NONE && draggingSlider == null) {
            String text = truncate(tooltip, 260);
            int tw = this.textRenderer.getWidth(text);
            int bx = Math.max(2, Math.min(mouseX + 10, vw() - tw - 12));
            int by = Math.max(2, Math.min(mouseY + 12, vh() - 18));
            RenderUtils.drawLiquidGlass(ctx, bx, by, tw + 10, 14, ACCENT);
            ctx.drawTextWithShadow(this.textRenderer, text, bx + 5, by + 3, TEXT_PRIMARY);
        }
    }

    private enum RowKind {
        MODULE,
        SETTING,
        MODULE_BIND
    }

    private record Row(RowKind kind, Module module, Setting<?> setting, int height) {
    }

    /** Module rows, each followed by its settings + KEYBIND row while expanded (right-click a module). */
    private List<Row> buildRows(NeonClient neon, PanelState panel) {
        List<Row> rows = new ArrayList<>();
        for (Module mod : getFilteredModules(neon, panel.category)) {
            if (!EXPANDED.contains(mod)) {
                rows.add(new Row(RowKind.MODULE, mod, null, ROW_HEIGHT + MODULE_GAP));
                continue;
            }
            rows.add(new Row(RowKind.MODULE, mod, null, ROW_HEIGHT));
            for (Setting<?> setting : mod.getSettings()) {
                if (!setting.isVisible()) {
                    continue;
                }
                int rowH = setting instanceof NumberSetting ? SLIDER_ROW_HEIGHT : ROW_HEIGHT;
                if (setting instanceof ColorSetting cs && COLOR_OPEN.contains(cs)) {
                    rowH += PICKER_HEIGHT;
                }
                rows.add(new Row(RowKind.SETTING, mod, setting, rowH));
            }
            rows.add(new Row(RowKind.MODULE_BIND, mod, null, ROW_HEIGHT + MODULE_GAP));
        }
        return rows;
    }

    private static int totalHeight(List<Row> rows) {
        int total = 0;
        for (Row row : rows) {
            total += row.height();
        }
        return total;
    }

    private int maxBodyHeight(PanelState panel) {
        return Math.min(MAX_PANEL_BODY_HEIGHT, Math.max(120, vh() - panel.y - HEADER_HEIGHT - 50));
    }

    private int bodyHeight(PanelState panel, List<Row> rows) {
        return panel.collapsed ? 0 : Math.min(maxBodyHeight(panel), Math.max(ROW_HEIGHT, totalHeight(rows)) + PANEL_PAD);
    }

    private void renderCategoryPanel(DrawContext ctx, NeonClient neon, PanelState panel, int mouseX, int mouseY) {
        List<Row> rows = buildRows(neon, panel);
        int contentH = totalHeight(rows);
        int bodyH = bodyHeight(panel, rows);

        // Ambient shadow
        RenderUtils.fillRoundedRect(ctx, panel.x + 1, panel.y + 2, PANEL_WIDTH, HEADER_HEIGHT + bodyH, PANEL_RADIUS + 1, 0x44000000);

        // Header
        drawGlassPanel(ctx, panel.x, panel.y, PANEL_WIDTH, HEADER_HEIGHT + bodyH);
        String headerTitle = panel.category.getDisplayName().toUpperCase(Locale.ROOT);
        int headerTextY = panel.y + (HEADER_HEIGHT - 8) / 2;
        ctx.drawTextWithShadow(this.textRenderer, headerTitle, panel.x + 7, headerTextY, TEXT_PRIMARY);
        boolean overCollapse = activeModal == ModalType.NONE && hoverWindow == panel
                && RenderUtils.isHovered(mouseX, mouseY, panel.x + PANEL_WIDTH - COLLAPSE_BTN_W, panel.y, COLLAPSE_BTN_W, HEADER_HEIGHT);
        String collapseGlyph = panel.collapsed ? "+" : "-";
        ctx.drawTextWithShadow(this.textRenderer, collapseGlyph,
                panel.x + PANEL_WIDTH - COLLAPSE_BTN_W / 2 - this.textRenderer.getWidth(collapseGlyph) / 2,
                headerTextY, overCollapse ? TEXT_PRIMARY : TEXT_MUTED);

        if (panel.collapsed) {
            return;
        }

        int bodyY = panel.y + HEADER_HEIGHT;
        ctx.drawHorizontalLine(panel.x + 6, panel.x + PANEL_WIDTH - 7, bodyY, 0x30FFFFFF);
        

        if (rows.isEmpty()) {
            ctx.drawTextWithShadow(this.textRenderer, "NONE", panel.x + 7, bodyY + 4, TEXT_MUTED);
            return;
        }

        int viewH = bodyH - PANEL_PAD;
        int maxScroll = Math.max(0, contentH - viewH);
        panel.scrollOffset = Math.max(0, Math.min(maxScroll, panel.scrollOffset));

        boolean inBody = activeModal == ModalType.NONE && hoverWindow == panel
                && RenderUtils.isHovered(mouseX, mouseY, panel.x, bodyY, PANEL_WIDTH, bodyH);

        ctx.enableScissor(panel.x + 1, bodyY + 1, panel.x + PANEL_WIDTH - 1, bodyY + viewH);
        int curY = bodyY - panel.scrollOffset;
        for (Row row : rows) {
            if (curY + row.height() > bodyY && curY < bodyY + bodyH) {
                boolean hovered = inBody && RenderUtils.isHovered(mouseX, mouseY, panel.x, curY, PANEL_WIDTH,
                        row.kind() == RowKind.SETTING ? row.height() : ROW_HEIGHT);
                switch (row.kind()) {
                    case MODULE -> renderModuleRow(ctx, panel, row.module(), curY, hovered);
                    case SETTING -> renderSettingRow(ctx, panel, row.setting(), curY, row.height(), hovered);
                    case MODULE_BIND -> renderBindRow(ctx, panel, row.module(), curY, hovered);
                }
                if (hovered) {
                    tooltip = switch (row.kind()) {
                        case MODULE -> row.module().getDescription();
                        case SETTING -> row.setting().getDescription();
                        case MODULE_BIND -> "Left click: set key  |  Right click: toggle / hold";
                    };
                }
            }
            curY += row.height();
        }
        ctx.disableScissor();
    }

    private void renderModuleRow(DrawContext ctx, PanelState panel, Module mod, int curY, boolean hovered) {
        if (mod.isEnabled()) {
            ctx.fill(panel.x + 1, curY, panel.x + PANEL_WIDTH - 1, curY + ROW_HEIGHT, ACCENT_FILL);
            ctx.fill(panel.x + 1, curY, panel.x + 3, curY + ROW_HEIGHT, ACCENT);
        } else if (hovered) {
            ctx.fill(panel.x + 1, curY, panel.x + PANEL_WIDTH - 1, curY + ROW_HEIGHT, BG_ROW_HOVER);
        }
        String display = truncate(formatModuleName(mod.getName()), PANEL_WIDTH - 34);
        ctx.drawTextWithShadow(this.textRenderer, display, panel.x + 7, curY + (ROW_HEIGHT - 8) / 2,
                mod.isEnabled() ? ACCENT_TEXT_ON : TEXT_PRIMARY);
        drawToggleSwitch(ctx, panel.x + PANEL_WIDTH - 24, curY + (ROW_HEIGHT - 9) / 2, mod.isEnabled());
    }

    private void renderSettingRow(DrawContext ctx, PanelState panel, Setting<?> setting, int y, int h, boolean hovered) {
        int x = panel.x;
        ctx.fill(x + 1, y, x + PANEL_WIDTH - 1, y + h, hovered ? BG_ROW_HOVER : SETTING_BG);
        String name = formatModuleName(setting.getName());
        int textY = y + (ROW_HEIGHT - 8) / 2;
        int right = x + PANEL_WIDTH - 8;

        if (setting instanceof BooleanSetting boolSetting) {
            drawLabel(ctx, name, x + 7, textY, PANEL_WIDTH - 40);
            drawToggleSwitch(ctx, x + PANEL_WIDTH - 24, y + (h - 9) / 2, boolSetting.get());
        } else if (setting instanceof NumberSetting numSetting) {
            String val = String.format(Locale.ROOT, "%.2f", numSetting.get()).replaceAll("\\.?0+$", "");
            int valW = this.textRenderer.getWidth(val);
            drawLabel(ctx, name, x + 7, textY, PANEL_WIDTH - 14 - valW - 8);
            ctx.drawTextWithShadow(this.textRenderer, val, right - valW, textY, ACCENT_TEXT_ON);
            double pct = (numSetting.getMax() > numSetting.getMin())
                    ? (numSetting.get() - numSetting.getMin()) / (numSetting.getMax() - numSetting.getMin())
                    : 0.0;
            int trackX = x + 7;
            int trackW = PANEL_WIDTH - 14;
            int trackY = y + 16;
            RenderUtils.fillRoundedRect(ctx, trackX, trackY, trackW, 3, 1, TOGGLE_OFF_TRACK);
            int fillW = (int) Math.round(trackW * pct);
            if (fillW > 0) {
                RenderUtils.fillRoundedRect(ctx, trackX, trackY, fillW, 3, 1, ACCENT);
            }
            RenderUtils.fillRoundedRect(ctx, trackX + fillW - 3, trackY - 2, 7, 7, 3, 0xFFFFFFFF);
        } else if (setting instanceof EnumSetting<?> enumSetting) {
            int pillW = drawValuePill(ctx, right, y, h, enumSetting.get().name(), ACCENT_TEXT_ON);
            drawLabel(ctx, name, x + 7, textY, PANEL_WIDTH - 14 - pillW - 6);
        } else if (setting instanceof ColorSetting colorSetting) {
            drawLabel(ctx, name, x + 7, textY, PANEL_WIDTH - 40);
            RenderUtils.fillRoundedRect(ctx, x + PANEL_WIDTH - 21, y + (ROW_HEIGHT - 9) / 2, 13, 9, 2, 0xFF000000 | colorSetting.get());
            if (COLOR_OPEN.contains(colorSetting)) {
                renderColorPicker(ctx, colorSetting, x + 7, y + ROW_HEIGHT + 1, PANEL_WIDTH - 14);
            }
        } else if (setting instanceof StringSetting stringSetting) {
            boolean editing = editingString == stringSetting;
            String shown = stringSetting.get().isEmpty() && !editing ? "(none)" : stringSetting.get() + (editing ? "_" : "");
            int pillW = drawValuePill(ctx, right, y, h, truncate(shown, 64), editing ? 0xFFFFFFFF : ACCENT_TEXT_ON);
            drawLabel(ctx, name, x + 7, textY, PANEL_WIDTH - 14 - pillW - 6);
        } else if (setting instanceof KeybindSetting keybindSetting) {
            boolean listening = listeningBindSetting == keybindSetting;
            String val = listening ? "..." : KeyNameUtils.formatBind(keybindSetting.get());
            int pillW = drawValuePill(ctx, right, y, h, val, listening ? 0xFFFF5566 : ACCENT_TEXT_ON);
            drawLabel(ctx, name, x + 7, textY, PANEL_WIDTH - 14 - pillW - 6);
        } else if (setting instanceof BlockListSetting listSetting) {
            drawLabel(ctx, name + " (" + listSetting.get().size() + ")", x + 7, textY, PANEL_WIDTH - 14);
        }
    }

    private float[] hsvOf(ColorSetting cs) {
        float[] hsv = COLOR_HSV.get(cs);
        int rgb = cs.get() & 0xFFFFFF;
        if (hsv == null || HsvUtil.toRgb(hsv[0], hsv[1], hsv[2]) != rgb) {
            hsv = HsvUtil.fromRgb(rgb);
            COLOR_HSV.put(cs, hsv);
        }
        return hsv;
    }

    private void renderColorPicker(DrawContext ctx, ColorSetting cs, int x, int y, int w) {
        float[] hsv = hsvOf(cs);
        for (int ch = 0; ch < 3; ch++) {
            int by = y + ch * (PICKER_BAR_H + PICKER_BAR_GAP);
            for (int i = 0; i < w; i++) {
                float t = w <= 1 ? 0f : (float) i / (w - 1);
                int rgb = switch (ch) {
                    case 0 -> HsvUtil.toRgb(t, 1f, 1f);
                    case 1 -> HsvUtil.toRgb(hsv[0], t, Math.max(hsv[2], 0.35f));
                    default -> HsvUtil.toRgb(hsv[0], hsv[1], t);
                };
                ctx.fill(x + i, by, x + i + 1, by + PICKER_BAR_H, 0xFF000000 | rgb);
            }
            float pos = ch == 0 ? hsv[0] : ch == 1 ? hsv[1] : hsv[2];
            int kx = x + Math.round(pos * (w - 1));
            ctx.fill(kx - 1, by - 1, kx + 2, by + PICKER_BAR_H + 1, 0xFFFFFFFF);
            ctx.fill(kx, by, kx + 1, by + PICKER_BAR_H, 0xFF000000);
        }
    }

    private void updateColorDrag(double mouseX) {
        if (draggingColor == null || colorBarW <= 1) return;
        float t = (float) Math.max(0.0, Math.min(1.0, (mouseX - colorBarX) / (colorBarW - 1)));
        float[] hsv = hsvOf(draggingColor).clone();
        hsv[colorChannel] = t;
        COLOR_HSV.put(draggingColor, hsv);
        draggingColor.set((draggingColor.get() & 0xFF000000) | HsvUtil.toRgb(hsv[0], hsv[1], hsv[2]));
    }

    private void renderBindRow(DrawContext ctx, PanelState panel, Module mod, int y, boolean hovered) {
        int x = panel.x;
        ctx.fill(x + 1, y, x + PANEL_WIDTH - 1, y + ROW_HEIGHT, hovered ? BG_ROW_HOVER : SETTING_BG);
        boolean listening = listeningBindModule == mod;
        KeybindSetting.Keybind bind = mod.getKeybind();
        String val = listening ? "..." : KeyNameUtils.formatBind(bind)
                + (bind.isBound() && bind.mode() == KeybindSetting.BindMode.HOLD ? " (HOLD)" : "");
        int pillW = drawValuePill(ctx, x + PANEL_WIDTH - 8, y, ROW_HEIGHT, val, listening ? 0xFFFF5566 : ACCENT_TEXT_ON);
        drawLabel(ctx, "KEYBIND", x + 7, y + (ROW_HEIGHT - 8) / 2, PANEL_WIDTH - 14 - pillW - 6);
    }

    private void drawLabel(DrawContext ctx, String text, int x, int y, int maxWidth) {
        ctx.drawTextWithShadow(this.textRenderer, truncate(text, Math.max(10, maxWidth)), x, y, TEXT_SETTING);
    }

    /** Right-aligned value pill (enum value, keybind). Returns its width. */
    private int drawValuePill(DrawContext ctx, int rightX, int y, int h, String text, int color) {
        int tw = this.textRenderer.getWidth(text);
        int pillW = tw + 8;
        RenderUtils.fillRoundedRect(ctx, rightX - pillW, y + 2, pillW, h - 4, 3, PILL_BG);
        ctx.drawTextWithShadow(this.textRenderer, text, rightX - pillW + 4, y + (h - 8) / 2, color);
        return pillW;
    }

    private void handleRowClick(PanelState panel, Row row, double mx, int button) {
        Module mod = row.module();
        switch (row.kind()) {
            case MODULE -> {
                if (button == 0) {
                    mod.toggle();
                    saveSoon();
                } else if (button == 1) {
                    if (!EXPANDED.remove(mod)) {
                        EXPANDED.add(mod);
                    }
                } else if (button == 2) {
                    editingModule = mod;
                    activeModal = ModalType.MODULE_SETTINGS;
                }
            }
            case SETTING -> handleSettingClick(row.setting(), panel.x + 7, PANEL_WIDTH - 14, mx, button);
            case MODULE_BIND -> {
                if (button == 0) {
                    listeningBindModule = mod;
                } else if (button == 1) {
                    KeybindSetting.Keybind kb = mod.getKeybind();
                    KeybindSetting.BindMode next = kb.mode() == KeybindSetting.BindMode.TOGGLE
                            ? KeybindSetting.BindMode.HOLD : KeybindSetting.BindMode.TOGGLE;
                    mod.setKeybind(new KeybindSetting.Keybind(kb.code(), kb.inputType(), next));
                    saveSoon();
                }
            }
        }
    }

    /** Rounded liquid-glass panel: translucent gradient, top sheen, bottom glow and a soft white rim. */
    private void drawGlassPanel(DrawContext ctx, int x, int y, int w, int h) {
        int r = PANEL_RADIUS + 1;
        RenderUtils.fillRoundedRect(ctx, x + 1, y + 3, w, h, r, 0x38000000);
        RenderUtils.fillRoundedGradient(ctx, x, y, w, h, r, 0x8C1B2130, 0xA60A0D16);
        RenderUtils.fillRoundedGradient(ctx, x + 1, y + 1, w - 2, Math.min(h - 2, HEADER_HEIGHT + 6), r - 1, 0x40FFFFFF, 0x04FFFFFF);
        RenderUtils.fillRoundedGradient(ctx, x + 1, y + h / 2, w - 2, h - h / 2 - 1, r - 1, 0x00000000, 0x224ADE80);
        RenderUtils.drawRoundedRim(ctx, x, y, w, h, r, 0x8CFFFFFF, 0x42FFFFFF, 0x56FFFFFF);
    }

    public static boolean matchesKeybindQuery(String rawQuery, String bindLabel) {
        if (rawQuery == null) return false;
        String trimmed = rawQuery.trim().toLowerCase(Locale.ROOT);
        if (!trimmed.startsWith("bind:")) return false;
        String target = trimmed.substring("bind:".length()).trim();
        String label = bindLabel == null ? "none" : bindLabel.trim().toLowerCase(Locale.ROOT);
        if (target.isEmpty()) {
            return !label.equals("none") && !label.isEmpty();
        }
        if (target.equals("none") || target.equals("unbound")) {
            return label.equals("none") || label.isEmpty();
        }
        return label.equals(target) || label.contains(target);
    }

    private List<Module> getSearchPanelModules(NeonClient neon) {
        if (neon == null) return List.of();
        List<Module> result = new ArrayList<>();
        if (searchQuery.isBlank()) {
            for (String fav : neon.getConfigManager().getFavorites()) {
                Module mod = neon.getModuleManager().getByName(fav);
                if (mod != null) {
                    result.add(mod);
                }
            }
            return result;
        }
        String trimmed = searchQuery.trim().toLowerCase(Locale.ROOT);
        if (trimmed.startsWith("bind:")) {
            for (Module mod : neon.getModuleManager().getAll()) {
                if (matchesKeybindQuery(trimmed, KeyNameUtils.formatBind(mod.getKeybind()))) {
                    result.add(mod);
                    if (result.size() >= 12) break;
                }
            }
            return result;
        }
        record Scored(Module mod, int score) {}
        List<Scored> scored = new ArrayList<>();
        for (Module mod : neon.getModuleManager().getAll()) {
            int s = Math.max(
                    FuzzySearch.score(searchQuery, mod.getName()),
                    FuzzySearch.score(searchQuery, formatModuleName(mod.getName()))
            );
            if (s < 0 && mod.getDescription() != null
                    && mod.getDescription().toLowerCase(Locale.ROOT).contains(trimmed)) {
                s = 1;
            }
            if (s >= 0) {
                scored.add(new Scored(mod, s));
            }
        }
        scored.sort((a, b) -> Integer.compare(b.score(), a.score()));
        int limit = Math.min(8, scored.size());
        for (int i = 0; i < limit; i++) {
            result.add(scored.get(i).mod());
        }
        return result;
    }

    private int searchPanelHeight(NeonClient neon) {
        int base = HEADER_HEIGHT + 22;
        List<Module> items = getSearchPanelModules(neon);
        if (items.isEmpty()) {
            return base;
        }
        return base + 12 + items.size() * 14 + 4;
    }

    private void renderSearchPanel(DrawContext ctx, int mouseX, int mouseY) {
        NeonClient neon = NeonClient.getInstance();
        List<Module> items = getSearchPanelModules(neon);
        int h = searchPanelHeight(neon);
        drawGlassPanel(ctx, searchPanelX, searchPanelY, PANEL_WIDTH, h);
        ctx.drawTextWithShadow(this.textRenderer, "SEARCH", searchPanelX + 7, searchPanelY + (HEADER_HEIGHT - 8) / 2, TEXT_PRIMARY);

        int bodyY = searchPanelY + HEADER_HEIGHT;
        ctx.drawHorizontalLine(searchPanelX + 6, searchPanelX + PANEL_WIDTH - 7, bodyY, 0x30FFFFFF);

        int boxX = searchPanelX + 4;
        int boxY = bodyY + 4;
        int boxW = PANEL_WIDTH - 8;
        int boxH = 14;
        RenderUtils.drawBox(ctx, boxX, boxY, boxW, boxH, BG_INPUT, searchFocused ? ACCENT : BORDER_PANEL);
        if (searchQuery.isEmpty() && !searchFocused) {
            ctx.drawTextWithShadow(this.textRenderer, "SEARCH MODULES..", boxX + 4, boxY + 3, TEXT_MUTED);
        } else {
            String txt = searchQuery + (searchFocused ? "_" : "");
            ctx.drawTextWithShadow(this.textRenderer, truncate(txt, boxW - 6), boxX + 4, boxY + 3, TEXT_PRIMARY);
        }

        if (!items.isEmpty() && neon != null) {
            int listY = boxY + boxH + 4;
            String section = searchQuery.isBlank() ? "FAVORITES" : "RESULTS";
            ctx.drawTextWithShadow(this.textRenderer, section, boxX + 2, listY, TEXT_MUTED);
            listY += 10;
            for (Module mod : items) {
                boolean hover = activeModal == ModalType.NONE && hoverWindow == SEARCH_WINDOW
                        && RenderUtils.isHovered(mouseX, mouseY, boxX, listY, boxW, 13);
                ctx.fill(boxX, listY, boxX + boxW, listY + 13, hover ? BG_ROW_HOVER : 0x4410141C);
                if (mod.isEnabled()) {
                    ctx.fill(boxX, listY, boxX + 2, listY + 13, ACCENT);
                }
                boolean fav = neon.getConfigManager().isFavorite(mod.getName());
                ctx.drawTextWithShadow(this.textRenderer, truncate(formatModuleName(mod.getName()), boxW - 18),
                        boxX + 5, listY + 3, mod.isEnabled() ? ACCENT_TEXT_ON : TEXT_PRIMARY);
                ctx.drawTextWithShadow(this.textRenderer, fav ? "*" : "+", boxX + boxW - 10, listY + 3,
                        fav ? 0xFFFBBF24 : TEXT_MUTED);
                listY += 14;
            }
        }
    }

    private void renderBottomBar(DrawContext ctx, int mouseX, int mouseY) {
        String[] labels = {"CONFIGS", "HUD", "FRIENDS", "MACROS", "PANIC"};
        int btnW = 54;
        int btnH = 15;
        int gap = 5;
        int totalW = labels.length * btnW + (labels.length - 1) * gap;
        int startX = (vw() - totalW) / 2;
        int y = vh() - 20;

        for (int i = 0; i < labels.length; i++) {
            int bx = startX + i * (btnW + gap);
            boolean hover = activeModal == ModalType.NONE && RenderUtils.isHovered(mouseX, mouseY, bx, y, btnW, btnH);
            RenderUtils.drawLiquidGlassButton(ctx, bx, y, btnW, btnH, true, hover, ACCENT);
            int tw = this.textRenderer.getWidth(labels[i]);
            ctx.drawTextWithShadow(this.textRenderer, labels[i], bx + (btnW - tw) / 2, y + 4, TEXT_PRIMARY);
        }
    }

    private void drawToggleSwitch(DrawContext ctx, int x, int y, boolean on) {
        int trackW = 17;
        int trackH = 9;
        RenderUtils.fillRoundedRect(ctx, x, y, trackW, trackH, 4, on ? ACCENT : TOGGLE_OFF_TRACK);
        int knobX = on ? (x + trackW - 7) : (x + 2);
        RenderUtils.fillRoundedRect(ctx, knobX, y + 2, 5, 5, 2, on ? 0xFFFFFFFF : TOGGLE_OFF_KNOB);
    }

    private void renderModuleSettingsModal(DrawContext ctx, Module mod, int mouseX, int mouseY) {
        ctx.fill(0, 0, vw(), vh(), 0x80020408);

        List<Setting<?>> visible = new ArrayList<>();
        for (Setting<?> s : mod.getSettings()) {
            if (s.isVisible()) visible.add(s);
        }

        int modalW = 260;
        int rowH = 17;
        int modalH = Math.min(22 + 16 + (visible.size() + 3) * rowH + 26, vh() - 24);
        int mx = (vw() - modalW) / 2;
        int my = (vh() - modalH) / 2;

        RenderUtils.drawBox(ctx, mx, my, modalW, modalH, BG_MODAL, ACCENT);
        ctx.fill(mx + 1, my + 1, mx + modalW - 1, my + 18, BG_HEADER);
        ctx.drawHorizontalLine(mx + 1, mx + modalW - 2, my + 18, BORDER_PANEL);
        ctx.drawTextWithShadow(this.textRenderer, formatModuleName(mod.getName()), mx + 8, my + 5, ACCENT_TEXT_ON);
        ctx.drawTextWithShadow(this.textRenderer, "X", mx + modalW - 12, my + 5, TEXT_MUTED);

        int curY = my + 22;
        ctx.drawTextWithShadow(this.textRenderer, truncate(mod.getDescription(), modalW - 16), mx + 8, curY, TEXT_MUTED);
        curY += 14;

        for (Setting<?> setting : visible) {
            renderModalSettingRow(ctx, setting, mx + 8, curY, modalW - 16, rowH, mouseX, mouseY);
            curY += rowH;
        }

        // Keybind row
        boolean bindHover = RenderUtils.isHovered(mouseX, mouseY, mx + 8, curY, modalW - 16, rowH);
        ctx.fill(mx + 8, curY, mx + modalW - 8, curY + rowH - 1, bindHover ? BG_ROW_HOVER : BG_INPUT);
        String bindVal = listeningBindModule == mod
                ? "[PRESS KEY...]"
                : KeyNameUtils.formatBind(mod.getKeybind()) + " (" + mod.getKeybind().mode().name() + ")";
        ctx.drawTextWithShadow(this.textRenderer, "KEYBIND", mx + 12, curY + 4, TEXT_PRIMARY);
        int bw = this.textRenderer.getWidth(bindVal);
        ctx.drawTextWithShadow(this.textRenderer, bindVal, mx + modalW - 12 - bw, curY + 4, ACCENT_TEXT_ON);
        curY += rowH;

        // Enabled & Drawn rows
        renderModalToggleRow(ctx, "ENABLED", mod.isEnabled(), mx + 8, curY, modalW - 16, rowH, mouseX, mouseY);
        curY += rowH;
        renderModalToggleRow(ctx, "DRAWN IN HUD", mod.isDrawn(), mx + 8, curY, modalW - 16, rowH, mouseX, mouseY);

        int btnY = my + modalH - 21;
        int btnW = 60;
        boolean rHover = RenderUtils.isHovered(mouseX, mouseY, mx + 8, btnY, btnW, 15);
        RenderUtils.drawBox(ctx, mx + 8, btnY, btnW, 15, rHover ? BG_ROW_HOVER : BG_HEADER, BORDER_PANEL);
        ctx.drawTextWithShadow(this.textRenderer, "RESET", mx + 22, btnY + 4, TEXT_PRIMARY);

        boolean dHover = RenderUtils.isHovered(mouseX, mouseY, mx + modalW - btnW - 8, btnY, btnW, 15);
        RenderUtils.drawBox(ctx, mx + modalW - btnW - 8, btnY, btnW, 15, dHover ? ACCENT : BG_HEADER, ACCENT);
        ctx.drawTextWithShadow(this.textRenderer, "DONE", mx + modalW - btnW + 10, btnY + 4, TEXT_PRIMARY);
    }

    private void renderModalToggleRow(DrawContext ctx, String label, boolean on, int x, int y, int w, int h, int mouseX, int mouseY) {
        boolean hover = RenderUtils.isHovered(mouseX, mouseY, x, y, w, h);
        ctx.fill(x, y, x + w, y + h - 1, hover ? BG_ROW_HOVER : BG_INPUT);
        ctx.drawTextWithShadow(this.textRenderer, label, x + 4, y + 4, TEXT_PRIMARY);
        drawToggleSwitch(ctx, x + w - 24, y + 4, on);
    }

    private void renderModalSettingRow(DrawContext ctx, Setting<?> setting, int x, int y, int w, int h, int mouseX, int mouseY) {
        boolean hover = RenderUtils.isHovered(mouseX, mouseY, x, y, w, h);
        ctx.fill(x, y, x + w, y + h - 1, hover ? BG_ROW_HOVER : BG_INPUT);

        String name = setting.getName().toUpperCase(Locale.ROOT);
        if (setting instanceof BooleanSetting boolSetting) {
            ctx.drawTextWithShadow(this.textRenderer, name, x + 4, y + 4, TEXT_PRIMARY);
            drawToggleSwitch(ctx, x + w - 24, y + 4, boolSetting.get());
        } else if (setting instanceof NumberSetting numSetting) {
            double pct = (numSetting.getMax() > numSetting.getMin())
                    ? (numSetting.get() - numSetting.getMin()) / (numSetting.getMax() - numSetting.getMin())
                    : 0.0;
            int barX = x + 96;
            int barW = w - 138;
            int barY = y + 7;
            ctx.fill(barX, barY, barX + barW, barY + 3, TOGGLE_OFF_TRACK);
            ctx.fill(barX, barY, barX + (int) Math.round(barW * pct), barY + 3, ACCENT);
            ctx.drawTextWithShadow(this.textRenderer, truncate(name, 88), x + 4, y + 4, TEXT_PRIMARY);
            String val = String.format(Locale.ROOT, "%.2f", numSetting.get()).replaceAll("\\.?0+$", "");
            int vw = this.textRenderer.getWidth(val);
            ctx.drawTextWithShadow(this.textRenderer, val, x + w - vw - 4, y + 4, ACCENT_TEXT_ON);
        } else if (setting instanceof EnumSetting<?> enumSetting) {
            ctx.drawTextWithShadow(this.textRenderer, name, x + 4, y + 4, TEXT_PRIMARY);
            String val = enumSetting.get().name();
            int vw = this.textRenderer.getWidth(val);
            ctx.drawTextWithShadow(this.textRenderer, val, x + w - vw - 4, y + 4, ACCENT_TEXT_ON);
        } else if (setting instanceof ColorSetting colorSetting) {
            ctx.drawTextWithShadow(this.textRenderer, name, x + 4, y + 4, TEXT_PRIMARY);
            RenderUtils.drawBox(ctx, x + w - 18, y + 4, 14, 9, colorSetting.get(), BORDER_PANEL);
        } else if (setting instanceof StringSetting stringSetting) {
            ctx.drawTextWithShadow(this.textRenderer, name, x + 4, y + 4, TEXT_PRIMARY);
            boolean editing = editingString == stringSetting;
            String val = stringSetting.get().isEmpty() && !editing ? "(none)" : stringSetting.get() + (editing ? "_" : "");
            int vw = this.textRenderer.getWidth(val);
            ctx.drawTextWithShadow(this.textRenderer, val, x + w - vw - 4, y + 4, editing ? 0xFFFFFFFF : ACCENT_TEXT_ON);
        } else if (setting instanceof KeybindSetting keybindSetting) {
            ctx.drawTextWithShadow(this.textRenderer, name, x + 4, y + 4, TEXT_PRIMARY);
            boolean listening = listeningBindSetting == keybindSetting;
            String val = listening ? "PRESS KEY..." : KeyNameUtils.formatBind(keybindSetting.get());
            int vw = this.textRenderer.getWidth(val);
            ctx.drawTextWithShadow(this.textRenderer, val, x + w - vw - 4, y + 4,
                    listening ? 0xFFFF5566 : ACCENT_TEXT_ON);
        } else if (setting instanceof BlockListSetting listSetting) {
            ctx.drawTextWithShadow(this.textRenderer, name + " (" + listSetting.get().size() + ")", x + 4, y + 4, TEXT_MUTED);
        }
    }

    private void renderConfigsModal(DrawContext ctx, NeonClient neon, int mouseX, int mouseY) {
        ctx.fill(0, 0, vw(), vh(), 0x80020408);
        int w = 240, h = 200;
        int x = (vw() - w) / 2, y = (vh() - h) / 2;
        RenderUtils.drawBox(ctx, x, y, w, h, BG_MODAL, ACCENT);
        ctx.fill(x + 1, y + 1, x + w - 1, y + 18, BG_HEADER);
        ctx.drawTextWithShadow(this.textRenderer, "CONFIGS (" + neon.getConfigManager().getActiveProfile() + ")", x + 8, y + 5, ACCENT_TEXT_ON);
        ctx.drawTextWithShadow(this.textRenderer, "X", x + w - 12, y + 5, TEXT_MUTED);

        int inY = y + 24;
        RenderUtils.drawBox(ctx, x + 8, inY, w - 70, 16, BG_INPUT, modalInputFocused ? ACCENT : BORDER_PANEL);
        String txt = modalInput.isEmpty() ? (modalInputFocused ? "_" : "Profile name...") : modalInput + (modalInputFocused ? "_" : "");
        ctx.drawTextWithShadow(this.textRenderer, txt, x + 12, inY + 4, modalInput.isEmpty() && !modalInputFocused ? TEXT_MUTED : TEXT_PRIMARY);

        int saveX = x + w - 56;
        boolean sHover = RenderUtils.isHovered(mouseX, mouseY, saveX, inY, 48, 16);
        RenderUtils.drawBox(ctx, saveX, inY, 48, 16, sHover ? ACCENT : BG_HEADER, ACCENT);
        ctx.drawTextWithShadow(this.textRenderer, "SAVE", saveX + 12, inY + 4, TEXT_PRIMARY);

        int curY = inY + 22;
        for (String name : neon.getConfigManager().listProfiles()) {
            if (curY + 17 > y + h - 6) break;
            boolean active = name.equals(neon.getConfigManager().getActiveProfile());
            boolean canDelete = !ConfigManager.DEFAULT_PROFILE.equals(name);
            boolean hover = RenderUtils.isHovered(mouseX, mouseY, x + 8, curY, w - 16, 16);
            ctx.fill(x + 8, curY, x + w - 8, curY + 15, hover ? BG_ROW_HOVER : BG_INPUT);
            if (active) ctx.fill(x + 8, curY, x + 10, curY + 15, ACCENT);
            ctx.drawTextWithShadow(this.textRenderer, truncate(name, w - 98), x + 14, curY + 4, active ? ACCENT_TEXT_ON : TEXT_PRIMARY);
            int loadX = canDelete ? (x + w - 72) : (x + w - 44);
            ctx.drawTextWithShadow(this.textRenderer, active ? "ACTIVE" : "LOAD", loadX, curY + 4, ACCENT_TEXT_ON);
            if (canDelete) {
                boolean delHover = RenderUtils.isHovered(mouseX, mouseY, x + w - 32, curY, 24, 15);
                ctx.drawTextWithShadow(this.textRenderer, "DEL", x + w - 28, curY + 4, delHover ? 0xFFFFFFFF : 0xFFFF5566);
            }
            curY += 17;
        }
    }

    private void renderFriendsModal(DrawContext ctx, NeonClient neon, int mouseX, int mouseY) {
        ctx.fill(0, 0, vw(), vh(), 0x80020408);
        int w = 240, h = 200;
        int x = (vw() - w) / 2, y = (vh() - h) / 2;
        RenderUtils.drawBox(ctx, x, y, w, h, BG_MODAL, ACCENT);
        ctx.fill(x + 1, y + 1, x + w - 1, y + 18, BG_HEADER);
        ctx.drawTextWithShadow(this.textRenderer, "FRIENDS (" + neon.getFriendManager().getFriends().size() + ")", x + 8, y + 5, ACCENT_TEXT_ON);
        ctx.drawTextWithShadow(this.textRenderer, "X", x + w - 12, y + 5, TEXT_MUTED);

        int inY = y + 24;
        RenderUtils.drawBox(ctx, x + 8, inY, w - 70, 16, BG_INPUT, modalInputFocused ? ACCENT : BORDER_PANEL);
        String txt = modalInput.isEmpty() ? (modalInputFocused ? "_" : "Username...") : modalInput + (modalInputFocused ? "_" : "");
        ctx.drawTextWithShadow(this.textRenderer, txt, x + 12, inY + 4, modalInput.isEmpty() && !modalInputFocused ? TEXT_MUTED : TEXT_PRIMARY);

        int addX = x + w - 56;
        boolean aHover = RenderUtils.isHovered(mouseX, mouseY, addX, inY, 48, 16);
        RenderUtils.drawBox(ctx, addX, inY, 48, 16, aHover ? ACCENT : BG_HEADER, ACCENT);
        ctx.drawTextWithShadow(this.textRenderer, "ADD", addX + 14, inY + 4, TEXT_PRIMARY);

        int curY = inY + 22;
        for (String friend : neon.getFriendManager().getFriends()) {
            if (curY + 17 > y + h - 6) break;
            boolean hover = RenderUtils.isHovered(mouseX, mouseY, x + 8, curY, w - 16, 16);
            ctx.fill(x + 8, curY, x + w - 8, curY + 15, hover ? BG_ROW_HOVER : BG_INPUT);
            ctx.drawTextWithShadow(this.textRenderer, friend, x + 14, curY + 4, 0xFF22C55E);
            ctx.drawTextWithShadow(this.textRenderer, "REMOVE", x + w - 48, curY + 4, 0xFFFF5566);
            curY += 17;
        }
    }

    private void renderMacrosModal(DrawContext ctx, NeonClient neon, int mouseX, int mouseY) {
        ctx.fill(0, 0, vw(), vh(), 0x80020408);
        int w = 310, h = 220;
        int x = (vw() - w) / 2, y = (vh() - h) / 2;
        List<MacroManager.Macro> macros = neon.getMacroManager().getMacros();

        RenderUtils.drawBox(ctx, x, y, w, h, BG_MODAL, ACCENT);
        ctx.fill(x + 1, y + 1, x + w - 1, y + 18, BG_HEADER);
        ctx.drawTextWithShadow(this.textRenderer, "MACROS (" + macros.size() + ")", x + 8, y + 5, ACCENT_TEXT_ON);
        ctx.drawTextWithShadow(this.textRenderer, "X", x + w - 12, y + 5, TEXT_MUTED);

        int inY = y + 24;
        int inputW = w - 126;
        RenderUtils.drawBox(ctx, x + 8, inY, inputW, 16, BG_INPUT, modalInputFocused ? ACCENT : BORDER_PANEL);
        String txt = modalInput.isEmpty()
                ? (modalInputFocused ? "_" : ".storage refresh or /home")
                : modalInput + (modalInputFocused ? "_" : "");
        ctx.drawTextWithShadow(this.textRenderer, truncate(txt, inputW - 8), x + 12, inY + 4,
                modalInput.isEmpty() && !modalInputFocused ? TEXT_MUTED : TEXT_PRIMARY);

        // Keybind selector button for new macro
        int bindX = x + 8 + inputW + 4;
        int bindW = 66;
        boolean bHover = RenderUtils.isHovered(mouseX, mouseY, bindX, inY, bindW, 16);
        RenderUtils.drawBox(ctx, bindX, inY, bindW, 16,
                listeningNewMacroBind ? 0x66FF3344 : (bHover ? BG_ROW_HOVER : BG_INPUT),
                listeningNewMacroBind ? 0xFFFF5566 : BORDER_PANEL);
        String bindLabel = listeningNewMacroBind ? "KEY..." : KeyNameUtils.formatBind(pendingMacroBind);
        int bw = this.textRenderer.getWidth(bindLabel);
        ctx.drawTextWithShadow(this.textRenderer, bindLabel, bindX + (bindW - bw) / 2, inY + 4,
                listeningNewMacroBind ? 0xFFFF5566 : ACCENT_TEXT_ON);

        // ADD button
        int addX = x + w - 44;
        boolean aHover = RenderUtils.isHovered(mouseX, mouseY, addX, inY, 36, 16);
        RenderUtils.drawBox(ctx, addX, inY, 36, 16, aHover ? ACCENT : BG_HEADER, ACCENT);
        ctx.drawTextWithShadow(this.textRenderer, "ADD", addX + 9, inY + 4, TEXT_PRIMARY);

        int curY = inY + 22;
        if (macros.isEmpty()) {
            ctx.drawTextWithShadow(this.textRenderer, "Type a command (.cmd, /cmd, chat), bind a key, click ADD",
                    x + 10, curY + 4, TEXT_MUTED);
        } else {
            for (MacroManager.Macro macro : macros) {
                if (curY + 18 > y + h - 8) break;
                boolean hover = RenderUtils.isHovered(mouseX, mouseY, x + 8, curY, w - 16, 16);
                ctx.fill(x + 8, curY, x + w - 8, curY + 16, hover ? BG_ROW_HOVER : BG_INPUT);

                // Keybind badge (click to rebind)
                int keyPillW = 48;
                boolean rebinding = macro.name().equals(rebindingMacroName);
                RenderUtils.drawBox(ctx, x + 10, curY + 2, keyPillW, 12,
                        rebinding ? 0x66FF3344 : BG_HEADER, rebinding ? 0xFFFF5566 : BORDER_PANEL);
                String kLabel = rebinding ? "KEY..." : KeyNameUtils.formatBind(macro.keybind());
                int kw = this.textRenderer.getWidth(kLabel);
                ctx.drawTextWithShadow(this.textRenderer, truncate(kLabel, keyPillW - 4),
                        x + 10 + Math.max(2, (keyPillW - kw) / 2), curY + 4,
                        rebinding ? 0xFFFF5566 : ACCENT_TEXT_ON);

                // Macro command text
                String cmdDisplay = truncate(macro.command(), w - 134);
                ctx.drawTextWithShadow(this.textRenderer, cmdDisplay, x + 64, curY + 4, TEXT_PRIMARY);

                // RUN & X buttons
                ctx.drawTextWithShadow(this.textRenderer, "RUN", x + w - 48, curY + 4, 0xFF22C55E);
                ctx.drawTextWithShadow(this.textRenderer, "X", x + w - 18, curY + 4, 0xFFFF5566);

                curY += 18;
            }
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = (click.x() / scale());
        double my = (click.y() / scale());
        int button = click.button();

        if (editingString != null) {
            editingString = null;
            saveSoon();
        }

        if (listeningBindModule != null) {
            if (button > 1) {
                listeningBindModule.setKeybind(KeybindSetting.Keybind.mouse(button, listeningBindModule.getKeybind().mode()));
                saveSoon();
            }
            listeningBindModule = null;
            return true;
        }
        if (listeningBindSetting != null) {
            if (button > 1) {
                listeningBindSetting.set(KeybindSetting.Keybind.mouse(button, listeningBindSetting.get().mode()));
                saveSoon();
            }
            listeningBindSetting = null;
            return true;
        }
        if (listeningNewMacroBind) {
            if (button > 1) {
                pendingMacroBind = KeybindSetting.Keybind.mouse(button, KeybindSetting.BindMode.TOGGLE);
            }
            listeningNewMacroBind = false;
            return true;
        }
        if (rebindingMacroName != null) {
            NeonClient neon = NeonClient.getInstance();
            if (neon != null && button > 1) {
                neon.getMacroManager().updateKeybind(rebindingMacroName,
                        KeybindSetting.Keybind.mouse(button, KeybindSetting.BindMode.TOGGLE));
                saveSoon();
            }
            rebindingMacroName = null;
            return true;
        }

        NeonClient neon = NeonClient.getInstance();
        if (neon == null) return super.mouseClicked(click, doubled);

        if (button > 1 && (System.nanoTime() - openedAtNanos) >= 150_000_000L
                && NeonClient.isOpenGuiKey(InputUtil.Type.MOUSE, button)) {
            close();
            return true;
        }

        if (activeModal == ModalType.MODULE_SETTINGS && editingModule != null) {
            return handleModuleModalClick(editingModule, mx, my, button);
        }
        if (activeModal == ModalType.CONFIGS) {
            return handleConfigsModalClick(neon, mx, my, button);
        }
        if (activeModal == ModalType.FRIENDS) {
            return handleFriendsModalClick(neon, mx, my, button);
        }
        if (activeModal == ModalType.MACROS) {
            return handleMacrosModalClick(neon, mx, my, button);
        }

        // Bottom-center buttons: CONFIGS, HUD, FRIENDS, MACROS, PANIC
        int btnCount = 5;
        int btnW = 54, btnH = 15, gap = 5;
        int totalW = btnCount * btnW + (btnCount - 1) * gap;
        int startX = (vw() - totalW) / 2;
        int by = vh() - 20;
        if (button == 0 && RenderUtils.isHovered(mx, my, startX, by, totalW, btnH)) {
            for (int i = 0; i < btnCount; i++) {
                int bx = startX + i * (btnW + gap);
                if (RenderUtils.isHovered(mx, my, bx, by, btnW, btnH)) {
                    if (i == 0) {
                        activeModal = ModalType.CONFIGS;
                        modalInput = "";
                        modalInputFocused = false;
                    } else if (i == 1) {
                        if (this.client != null) this.client.setScreen(new HudEditorScreen(this));
                    } else if (i == 2) {
                        activeModal = ModalType.FRIENDS;
                        modalInput = "";
                        modalInputFocused = false;
                    } else if (i == 3) {
                        activeModal = ModalType.MACROS;
                        modalInput = "";
                        modalInputFocused = true;
                        pendingMacroBind = KeybindSetting.Keybind.NONE;
                        listeningNewMacroBind = false;
                        rebindingMacroName = null;
                    } else {
                        neon.getModuleManager().disableAll();
                        saveSoon();
                    }
                    return true;
                }
            }
        }

        // Z-order: only the topmost window under the cursor gets the click, and it comes to the front
        Object target = topWindowAt(mx, my);
        bringToFront(target);

        if (target == SEARCH_WINDOW) {
            if (RenderUtils.isHovered(mx, my, searchPanelX, searchPanelY, PANEL_WIDTH, HEADER_HEIGHT)) {
                if (button == 0) {
                    draggingSearch = true;
                    dragOffsetX = mx - searchPanelX;
                    dragOffsetY = my - searchPanelY;
                }
                return true;
            }
            int boxX = searchPanelX + 4;
            int boxY = searchPanelY + HEADER_HEIGHT + 4;
            int boxW = PANEL_WIDTH - 8;
            int boxH = 14;
            if (RenderUtils.isHovered(mx, my, boxX, boxY, boxW, boxH)) {
                searchFocused = true;
                return true;
            }
            List<Module> items = getSearchPanelModules(neon);
            int listY = boxY + boxH + 14;
            for (Module mod : items) {
                if (RenderUtils.isHovered(mx, my, boxX, listY, boxW, 13)) {
                    if (button == 0 && mx >= boxX + boxW - 14) {
                        neon.getConfigManager().toggleFavorite(mod.getName());
                        saveSoon();
                    } else if (button == 0) {
                        mod.toggle();
                        saveSoon();
                    } else if (button == 1) {
                        editingModule = mod;
                        activeModal = ModalType.MODULE_SETTINGS;
                    }
                    return true;
                }
                listY += 14;
            }
            searchFocused = true;
            return true;
        }
        searchFocused = false;

        if (target instanceof PanelState panel) {
            if (RenderUtils.isHovered(mx, my, panel.x, panel.y, PANEL_WIDTH, HEADER_HEIGHT)) {
                if (button == 0 && mx >= panel.x + PANEL_WIDTH - COLLAPSE_BTN_W) {
                    panel.collapsed = !panel.collapsed;
                } else if (button == 0) {
                    draggingPanel = panel;
                    dragOffsetX = mx - panel.x;
                    dragOffsetY = my - panel.y;
                } else if (button == 1) {
                    panel.collapsed = !panel.collapsed;
                }
                return true;
            }
            if (panel.collapsed) {
                return true;
            }

            List<Row> rows = buildRows(neon, panel);
            int bodyY = panel.y + HEADER_HEIGHT;
            int curY = bodyY - panel.scrollOffset;
            for (Row row : rows) {
                if (RenderUtils.isHovered(mx, my, panel.x, curY, PANEL_WIDTH, row.height())) {
                    if (row.kind() != RowKind.SETTING && my - curY >= ROW_HEIGHT) {
                        return true; // clicked the empty gap between modules
                    }
                    if (row.kind() == RowKind.SETTING && row.setting() instanceof ColorSetting cs
                            && COLOR_OPEN.contains(cs) && button == 0 && my - curY >= ROW_HEIGHT + 1) {
                        int ch = (int) ((my - curY - ROW_HEIGHT - 1) / (PICKER_BAR_H + PICKER_BAR_GAP));
                        draggingColor = cs;
                        colorChannel = Math.max(0, Math.min(2, ch));
                        colorBarX = panel.x + 7;
                        colorBarW = PANEL_WIDTH - 14;
                        updateColorDrag(mx);
                        return true;
                    }
                    if (row.kind() == RowKind.SETTING && row.setting() instanceof ColorSetting cs && button == 0) {
                        if (!COLOR_OPEN.remove(cs)) {
                            COLOR_OPEN.add(cs);
                        }
                        return true;
                    }
                    handleRowClick(panel, row, mx, button);
                    return true;
                }
                curY += row.height();
            }
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    private boolean handleModuleModalClick(Module mod, double mx, double my, int button) {
        List<Setting<?>> visible = new ArrayList<>();
        for (Setting<?> s : mod.getSettings()) {
            if (s.isVisible()) visible.add(s);
        }

        int modalW = 260, rowH = 17;
        int modalH = Math.min(22 + 16 + (visible.size() + 3) * rowH + 26, vh() - 24);
        int x = (vw() - modalW) / 2;
        int y = (vh() - modalH) / 2;

        if (!RenderUtils.isHovered(mx, my, x, y, modalW, modalH)
                || (button == 0 && RenderUtils.isHovered(mx, my, x + modalW - 18, y, 18, 18))) {
            activeModal = ModalType.NONE;
            editingModule = null;
            return true;
        }

        int btnY = y + modalH - 21;
        int btnW = 60;
        if (button == 0 && RenderUtils.isHovered(mx, my, x + 8, btnY, btnW, 15)) {
            for (Setting<?> s : mod.getSettings()) s.reset();
            saveSoon();
            return true;
        }
        if (button == 0 && RenderUtils.isHovered(mx, my, x + modalW - btnW - 8, btnY, btnW, 15)) {
            activeModal = ModalType.NONE;
            editingModule = null;
            return true;
        }

        int curY = y + 36;
        for (Setting<?> setting : visible) {
            if (RenderUtils.isHovered(mx, my, x + 8, curY, modalW - 16, rowH)) {
                handleSettingClick(setting, x + 8 + 96, (modalW - 16) - 138, mx, button);
                return true;
            }
            curY += rowH;
        }

        if (RenderUtils.isHovered(mx, my, x + 8, curY, modalW - 16, rowH)) {
            if (button == 0) {
                listeningBindModule = mod;
            } else if (button == 1) {
                KeybindSetting.Keybind kb = mod.getKeybind();
                KeybindSetting.BindMode next = kb.mode() == KeybindSetting.BindMode.TOGGLE
                        ? KeybindSetting.BindMode.HOLD : KeybindSetting.BindMode.TOGGLE;
                mod.setKeybind(new KeybindSetting.Keybind(kb.code(), kb.inputType(), next));
                saveSoon();
            }
            return true;
        }
        curY += rowH;

        if (button == 0 && RenderUtils.isHovered(mx, my, x + 8, curY, modalW - 16, rowH)) {
            mod.toggle();
            saveSoon();
            return true;
        }
        curY += rowH;

        if (button == 0 && RenderUtils.isHovered(mx, my, x + 8, curY, modalW - 16, rowH)) {
            mod.setDrawn(!mod.isDrawn());
            saveSoon();
            return true;
        }
        return true;
    }

    private boolean handleConfigsModalClick(NeonClient neon, double mx, double my, int button) {
        int w = 240, h = 200;
        int x = (vw() - w) / 2, y = (vh() - h) / 2;
        if (!RenderUtils.isHovered(mx, my, x, y, w, h)
                || (button == 0 && RenderUtils.isHovered(mx, my, x + w - 18, y, 18, 18))) {
            activeModal = ModalType.NONE;
            return true;
        }
        if (button != 0) return true;

        int inY = y + 24;
        if (RenderUtils.isHovered(mx, my, x + 8, inY, w - 70, 16)) {
            modalInputFocused = true;
            return true;
        }
        modalInputFocused = false;

        if (RenderUtils.isHovered(mx, my, x + w - 56, inY, 48, 16)) {
            String target = modalInput.isBlank() ? neon.getConfigManager().getActiveProfile() : modalInput.trim();
            neon.getConfigManager().saveProfile(target);
            modalInput = "";
            return true;
        }

        int curY = inY + 22;
        for (String name : neon.getConfigManager().listProfiles()) {
            if (curY + 17 > y + h - 6) break;
            boolean canDelete = !ConfigManager.DEFAULT_PROFILE.equals(name);
            if (canDelete && RenderUtils.isHovered(mx, my, x + w - 32, curY, 24, 15)) {
                neon.getConfigManager().deleteProfile(name);
                return true;
            }
            if (RenderUtils.isHovered(mx, my, x + 8, curY, w - 16, 16)) {
                neon.getConfigManager().loadProfile(name);
                return true;
            }
            curY += 17;
        }
        return true;
    }

    private boolean handleFriendsModalClick(NeonClient neon, double mx, double my, int button) {
        int w = 240, h = 200;
        int x = (vw() - w) / 2, y = (vh() - h) / 2;
        if (!RenderUtils.isHovered(mx, my, x, y, w, h)
                || (button == 0 && RenderUtils.isHovered(mx, my, x + w - 18, y, 18, 18))) {
            activeModal = ModalType.NONE;
            return true;
        }
        if (button != 0) return true;

        int inY = y + 24;
        if (RenderUtils.isHovered(mx, my, x + 8, inY, w - 70, 16)) {
            modalInputFocused = true;
            return true;
        }
        modalInputFocused = false;

        if (RenderUtils.isHovered(mx, my, x + w - 56, inY, 48, 16) && !modalInput.isBlank()) {
            neon.getFriendManager().add(modalInput.trim());
            modalInput = "";
            saveSoon();
            return true;
        }

        int curY = inY + 22;
        for (String friend : new ArrayList<>(neon.getFriendManager().getFriends())) {
            if (RenderUtils.isHovered(mx, my, x + 8, curY, w - 16, 16)) {
                neon.getFriendManager().remove(friend);
                saveSoon();
                return true;
            }
            curY += 17;
        }
        return true;
    }

    private boolean handleMacrosModalClick(NeonClient neon, double mx, double my, int button) {
        int w = 310, h = 220;
        int x = (vw() - w) / 2, y = (vh() - h) / 2;
        if (!RenderUtils.isHovered(mx, my, x, y, w, h)
                || (button == 0 && RenderUtils.isHovered(mx, my, x + w - 18, y, 18, 18))) {
            activeModal = ModalType.NONE;
            listeningNewMacroBind = false;
            rebindingMacroName = null;
            return true;
        }
        if (button != 0) return true;

        int inY = y + 24;
        int inputW = w - 126;
        if (RenderUtils.isHovered(mx, my, x + 8, inY, inputW, 16)) {
            modalInputFocused = true;
            return true;
        }
        modalInputFocused = false;

        int bindX = x + 8 + inputW + 4;
        int bindW = 66;
        if (RenderUtils.isHovered(mx, my, bindX, inY, bindW, 16)) {
            listeningNewMacroBind = true;
            rebindingMacroName = null;
            return true;
        }

        int addX = x + w - 44;
        if (RenderUtils.isHovered(mx, my, addX, inY, 36, 16) && !modalInput.isBlank()) {
            String cmd = modalInput.trim();
            String autoName = "macro" + (neon.getMacroManager().getMacros().size() + 1);
            int idx = 1;
            while (neon.getMacroManager().getByName(autoName) != null) {
                autoName = "macro" + (++idx);
            }
            neon.getMacroManager().add(autoName, pendingMacroBind, cmd);
            modalInput = "";
            pendingMacroBind = KeybindSetting.Keybind.NONE;
            saveSoon();
            return true;
        }

        int curY = inY + 22;
        for (MacroManager.Macro macro : new ArrayList<>(neon.getMacroManager().getMacros())) {
            if (curY + 18 > y + h - 8) break;
            // Keybind pill -> click to rebind
            if (RenderUtils.isHovered(mx, my, x + 10, curY + 2, 48, 12)) {
                rebindingMacroName = macro.name();
                listeningNewMacroBind = false;
                return true;
            }
            // RUN button
            if (RenderUtils.isHovered(mx, my, x + w - 52, curY, 26, 16)) {
                neon.getMacroManager().execute(macro);
                return true;
            }
            // X delete button
            if (RenderUtils.isHovered(mx, my, x + w - 24, curY, 18, 16)) {
                neon.getMacroManager().remove(macro.name());
                saveSoon();
                return true;
            }
            curY += 18;
        }
        return true;
    }

    private void handleSettingClick(Setting<?> setting, int barX, int barW, double mouseX, int button) {
        if (setting instanceof KeybindSetting keybindSetting) {
            if (button == 0) {
                listeningBindSetting = keybindSetting;
            } else if (button == 1) {
                keybindSetting.set(KeybindSetting.Keybind.NONE);
                saveSoon();
            }
            return;
        }
        if (button != 0) return;
        if (setting instanceof StringSetting stringSetting) {
            if (this.client != null) {
                this.client.setScreen(new com.neonclient.ui.TextInputScreen(this, stringSetting, this::saveSoon));
            }
            return;
        }
        if (setting instanceof BooleanSetting boolSetting) {
            boolSetting.toggle();
            saveSoon();
        } else if (setting instanceof NumberSetting numSetting) {
            frozenScale = scale();
            draggingSlider = numSetting;
            sliderX = barX;
            sliderWidth = barW;
            updateSlider(mouseX);
        } else if (setting instanceof EnumSetting<?> enumSetting) {
            enumSetting.cycle();
            saveSoon();
        } else if (setting instanceof ColorSetting colorSetting) {
            int current = colorSetting.get();
            int nextIdx = 0;
            for (int i = 0; i < COLOR_PRESETS.length; i++) {
                if (COLOR_PRESETS[i] == current) {
                    nextIdx = (i + 1) % COLOR_PRESETS.length;
                    break;
                }
            }
            colorSetting.set(COLOR_PRESETS[nextIdx]);
            saveSoon();
        }
    }

    private void updateSlider(double mouseX) {
        if (draggingSlider == null || sliderWidth <= 0) return;
        double pct = Math.max(0.0, Math.min(1.0, (mouseX - sliderX) / sliderWidth));
        draggingSlider.set(draggingSlider.getMin() + pct * (draggingSlider.getMax() - draggingSlider.getMin()));
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (draggingColor != null) {
            updateColorDrag(click.x() / scale());
            return true;
        }
        if (draggingSlider != null) {
            updateSlider((click.x() / scale()));
            return true;
        }
        if (draggingSearch) {
            searchPanelX = (int) Math.max(4, Math.min(vw() - PANEL_WIDTH - 4, (click.x() / scale()) - dragOffsetX));
            searchPanelY = (int) Math.max(4, Math.min(vh() - HEADER_HEIGHT - 24, (click.y() / scale()) - dragOffsetY));
            return true;
        }
        if (draggingPanel != null) {
            draggingPanel.x = (int) Math.max(4, Math.min(vw() - PANEL_WIDTH - 4, (click.x() / scale()) - dragOffsetX));
            draggingPanel.y = (int) Math.max(4, Math.min(vh() - HEADER_HEIGHT - 4, (click.y() / scale()) - dragOffsetY));
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (draggingColor != null) {
            draggingColor = null;
            saveSoon();
            return true;
        }
        if (draggingSlider != null) {
            draggingSlider = null;
            frozenScale = -1.0f;
            saveSoon();
            return true;
        }
        if (draggingSearch) {
            draggingSearch = false;
            return true;
        }
        if (draggingPanel != null) {
            draggingPanel = null;
            return true;
        }
        return super.mouseReleased(click);
    }

    private boolean ctrlHeld() {
        if (this.client == null) return false;
        long h = this.client.getWindow().getHandle();
        return GLFW.glfwGetKey(h, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(h, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (activeModal != ModalType.NONE) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        NeonClient neon = NeonClient.getInstance();
        if (neon != null && ctrlHeld() && verticalAmount != 0.0) {
            ClientSettingsModule cs = neon.getModuleManager().get(ClientSettingsModule.class);
            if (cs != null) {
                cs.changeSize(verticalAmount > 0 ? 1 : -1);
                saveSoon();
                return true;
            }
        }
        double mx = mouseX / scale();
        double my = mouseY / scale();
        if (neon != null) {
            Object target = topWindowAt(mx, my);
            if (target instanceof PanelState panel && !panel.collapsed) {
                panel.scrollOffset -= (int) Math.round(verticalAmount * 14.0);
                return true;
            }
            if (target != null) {
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();

        if (editingString != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                editingString = null;
                saveSoon();
            } else if ((input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 && key == GLFW.GLFW_KEY_V) {
                // paste (newlines removed, cut to the maximum length)
                String clip = this.client == null ? null : this.client.keyboard.getClipboard();
                if (clip != null) {
                    String cleaned = clip.replaceAll("[\\r\\n\\t]+", " ");
                    String joined = editingString.get() + cleaned;
                    editingString.set(joined.length() > editingString.getMaxLength()
                            ? joined.substring(0, editingString.getMaxLength()) : joined);
                }
            } else if (((input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0
                    && (key == GLFW.GLFW_KEY_A || key == GLFW.GLFW_KEY_BACKSPACE))
                    || key == GLFW.GLFW_KEY_DELETE) {
                editingString.set(""); // clear the whole field
            } else if (key == GLFW.GLFW_KEY_BACKSPACE) {
                String cur = editingString.get();
                if (!cur.isEmpty()) {
                    editingString.set(cur.substring(0, cur.length() - 1));
                }
            }
            return true;
        }

        if (listeningBindModule != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                listeningBindModule.setKeybind(KeybindSetting.Keybind.NONE);
            } else if (key != GLFW.GLFW_KEY_UNKNOWN) {
                listeningBindModule.setKeybind(KeybindSetting.Keybind.key(key, listeningBindModule.getKeybind().mode()));
            }
            listeningBindModule = null;
            saveSoon();
            return true;
        }
        if (listeningBindSetting != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                listeningBindSetting.set(KeybindSetting.Keybind.NONE);
            } else if (key != GLFW.GLFW_KEY_UNKNOWN) {
                listeningBindSetting.set(KeybindSetting.Keybind.key(key, listeningBindSetting.get().mode()));
            }
            listeningBindSetting = null;
            saveSoon();
            return true;
        }
        if (listeningNewMacroBind) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                pendingMacroBind = KeybindSetting.Keybind.NONE;
            } else if (key != GLFW.GLFW_KEY_UNKNOWN) {
                pendingMacroBind = KeybindSetting.Keybind.key(key);
            }
            listeningNewMacroBind = false;
            return true;
        }
        if (rebindingMacroName != null) {
            NeonClient neon = NeonClient.getInstance();
            if (neon != null) {
                if (key == GLFW.GLFW_KEY_ESCAPE) {
                    neon.getMacroManager().updateKeybind(rebindingMacroName, KeybindSetting.Keybind.NONE);
                } else if (key != GLFW.GLFW_KEY_UNKNOWN) {
                    neon.getMacroManager().updateKeybind(rebindingMacroName, KeybindSetting.Keybind.key(key));
                }
                saveSoon();
            }
            rebindingMacroName = null;
            return true;
        }

        NeonClient neon = NeonClient.getInstance();
        if (neon != null && (System.nanoTime() - openedAtNanos) >= 150_000_000L) {
            if (NeonClient.isOpenGuiKey(InputUtil.Type.KEYSYM, key)) {
                close();
                return true;
            }
        }

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (activeModal != ModalType.NONE) {
                activeModal = ModalType.NONE;
                editingModule = null;
                return true;
            }
            if (!searchQuery.isEmpty()) {
                searchQuery = "";
                return true;
            }
            close();
            return true;
        }

        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if ((activeModal == ModalType.CONFIGS || activeModal == ModalType.FRIENDS || activeModal == ModalType.MACROS)
                    && !modalInput.isEmpty()) {
                modalInput = modalInput.substring(0, modalInput.length() - 1);
                return true;
            }
            if (activeModal == ModalType.NONE && !searchQuery.isEmpty()) {
                searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                return true;
            }
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (editingString != null) {
            if (input.isValidChar() && editingString.get().length() < editingString.getMaxLength()) {
                editingString.set(editingString.get() + input.asString());
            }
            return true;
        }
        if (listeningBindModule != null || listeningBindSetting != null || listeningNewMacroBind || rebindingMacroName != null) {
            return true;
        }
        if (input.isValidChar()) {
            if (activeModal == ModalType.CONFIGS || activeModal == ModalType.FRIENDS || activeModal == ModalType.MACROS) {
                modalInputFocused = true;
                modalInput += input.asString();
                return true;
            }
            if (activeModal == ModalType.NONE) {
                searchFocused = true;
                searchQuery += input.asString();
                return true;
            }
        }
        return super.charTyped(input);
    }

    @Override
    public void close() {
        NeonClient neon = NeonClient.getInstance();
        if (neon != null) neon.getConfigManager().save();
        if (this.client != null) this.client.setScreen(parent);
    }

    private void saveSoon() {
        NeonClient neon = NeonClient.getInstance();
        if (neon != null) neon.getConfigManager().scheduleSave();
    }

    private List<Module> getFilteredModules(NeonClient neon, Category category) {
        List<Module> all = neon.getModuleManager().getByCategory(category);
        if (searchQuery.isBlank()) return all;
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        if (q.startsWith("bind:")) {
            List<Module> out = new ArrayList<>();
            for (Module mod : all) {
                if (matchesKeybindQuery(q, KeyNameUtils.formatBind(mod.getKeybind()))) {
                    out.add(mod);
                }
            }
            return out;
        }
        record Scored(Module mod, int score) {}
        List<Scored> scored = new ArrayList<>();
        for (Module mod : all) {
            int score = Math.max(
                    FuzzySearch.score(q, mod.getName()),
                    FuzzySearch.score(q, formatModuleName(mod.getName()))
            );
            if (score < 0 && mod.getDescription() != null
                    && mod.getDescription().toLowerCase(Locale.ROOT).contains(q)) {
                score = 1;
            }
            if (score >= 0) {
                scored.add(new Scored(mod, score));
            }
        }
        scored.sort((a, b) -> Integer.compare(b.score(), a.score()));
        List<Module> out = new ArrayList<>(scored.size());
        for (Scored s : scored) {
            out.add(s.mod());
        }
        return out;
    }

    /**
     * Converts CamelCase module names (e.g. {@code AutoDoubleHand}, {@code ChunkFinder})
     * into uppercase spaced labels ({@code AUTO DOUBLE HAND}, {@code CHUNK FINDER}).
     */
    private static String formatModuleName(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String spaced = raw.replaceAll("([a-z])([A-Z])", "$1 $2")
                .replaceAll("([A-Z]+)([A-Z][a-z])", "$1 $2");
        return spaced.toUpperCase(Locale.ROOT);
    }

    private String truncate(String text, int maxWidth) {
        if (text == null || text.isEmpty() || this.textRenderer.getWidth(text) <= maxWidth) {
            return text == null ? "" : text;
        }
        String ellipsis = "...";
        int limit = Math.max(0, maxWidth - this.textRenderer.getWidth(ellipsis));
        return this.textRenderer.trimToWidth(text, limit) + ellipsis;
    }

    private static final class PanelState {
        final Category category;
        int x;
        int y;
        boolean collapsed;
        int scrollOffset;

        PanelState(Category category, int x, int y) {
            this.category = category;
            this.x = x;
            this.y = y;
        }
    }
}
