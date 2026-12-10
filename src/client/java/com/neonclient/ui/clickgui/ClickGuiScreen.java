package com.neonclient.ui.clickgui;

import com.neonclient.NeonClient;
import com.neonclient.macro.MacroManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.misc.ClickGuiModule;
import com.neonclient.setting.BlockListSetting;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.setting.Setting;
import com.neonclient.ui.hud.HudEditorScreen;
import com.neonclient.util.KeyNameUtils;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
    private static final int PANEL_WIDTH = 104;
    private static final int HEADER_HEIGHT = 15;
    private static final int ROW_HEIGHT = 13;
    private static final int MAX_PANEL_BODY_HEIGHT = 270;

    private static final int BG_PANEL = 0xD812151E;
    private static final int BG_HEADER = 0xE8161A25;
    private static final int BG_INPUT = 0xE00D1017;
    private static final int BG_MODAL = 0xF012151E;
    private static final int BG_ROW_HOVER = 0x26FFFFFF;
    private static final int BORDER_PANEL = 0xFF232938;
    private static final int ACCENT_BLUE = 0xFF4E7CFF;
    private static final int ACCENT_BLUE_FILL = 0x2A4E7CFF;
    private static final int ACCENT_TEXT_ON = 0xFF7EA8FF;
    private static final int TEXT_PRIMARY = 0xFFE6ECF5;
    private static final int TEXT_MUTED = 0xFF8C96A8;
    private static final int TOGGLE_OFF_TRACK = 0xFF282E3E;
    private static final int TOGGLE_OFF_KNOB = 0xFF9AA5B8;

    private static final int[] COLOR_PRESETS = {
            0xFFFF3344, 0xFF4E7CFF, 0xFF00E5FF, 0xFF22C55E, 0xFFF59E0B, 0xFFA855F7
    };

    private static final Map<Category, PanelState> PANEL_STATES = new EnumMap<>(Category.class);
    /** Marker for the SEARCH panel inside {@link #Z_ORDER}. */
    private static final Object SEARCH_WINDOW = new Object();
    /** Window z-order, bottom to top: the last entry is drawn last and receives input first. */
    private static final List<Object> Z_ORDER = new ArrayList<>();
    private static int searchPanelX = -1;
    private static int searchPanelY = -1;

    private final Screen parent;
    private final long openedAtNanos = System.nanoTime();

    private ModalType activeModal = ModalType.NONE;
    private Module editingModule = null;

    private String searchQuery = "";
    private boolean searchFocused = false;
    private String modalInput = "";
    private boolean modalInputFocused = false;

    private Object hoverWindow = null;
    private PanelState draggingPanel = null;
    private boolean draggingSearch = false;
    private double dragOffsetX;
    private double dragOffsetY;

    private NumberSetting draggingSlider;
    private int sliderX;
    private int sliderWidth;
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
        if (PANEL_STATES.isEmpty() || searchPanelX < 0) {
            layoutDefaultPanels();
        }
    }

    private void layoutDefaultPanels() {
        PANEL_STATES.clear();
        Z_ORDER.clear();
        Category[] cats = Category.values();
        int totalCols = cats.length + 1; // +1 for SEARCH panel on the right
        int gap = 6;
        int totalW = totalCols * PANEL_WIDTH + (totalCols - 1) * gap;
        int startX = Math.max(8, (this.width - totalW) / 2);
        int startY = 18;

        int x = startX;
        int y = startY;
        for (Category cat : cats) {
            if (x + PANEL_WIDTH > this.width - 6 && x > startX) {
                x = startX;
                y += 165;
            }
            PANEL_STATES.put(cat, new PanelState(cat, x, y));
            x += PANEL_WIDTH + gap;
        }
        if (x + PANEL_WIDTH > this.width - 6) {
            x = startX;
            y += 165;
        }
        searchPanelX = x;
        searchPanelY = y;
        ensureZOrder();
    }

    /** Makes sure every window is in {@link #Z_ORDER} exactly once (new windows start on top). */
    private static void ensureZOrder() {
        Z_ORDER.removeIf(w -> w != SEARCH_WINDOW && !PANEL_STATES.containsValue(w));
        for (Category cat : Category.values()) {
            PanelState panel = PANEL_STATES.get(cat);
            if (panel != null && !Z_ORDER.contains(panel)) {
                Z_ORDER.add(0, panel);
            }
        }
        if (!Z_ORDER.contains(SEARCH_WINDOW)) {
            Z_ORDER.add(SEARCH_WINDOW);
        }
    }

    private void bringToFront(Object window) {
        if (Z_ORDER.isEmpty() || Z_ORDER.get(Z_ORDER.size() - 1) != window) {
            Z_ORDER.remove(window);
            Z_ORDER.add(window);
        }
    }

    /** Screen rectangle {x, y, w, h} of a window exactly as it is drawn. */
    private int[] windowBounds(Object window) {
        if (window == SEARCH_WINDOW) {
            return new int[]{searchPanelX, searchPanelY, PANEL_WIDTH, HEADER_HEIGHT + 22};
        }
        PanelState panel = (PanelState) window;
        int bodyH = 0;
        NeonClient neon = NeonClient.getInstance();
        if (!panel.collapsed && neon != null) {
            int contentH = getFilteredModules(neon, panel.category).size() * ROW_HEIGHT;
            bodyH = Math.min(MAX_PANEL_BODY_HEIGHT, Math.max(ROW_HEIGHT, contentH));
        }
        return new int[]{panel.x, panel.y, PANEL_WIDTH, HEADER_HEIGHT + bodyH};
    }

    /** Topmost window under the cursor, or null. */
    private Object topWindowAt(double mx, double my) {
        for (int i = Z_ORDER.size() - 1; i >= 0; i--) {
            int[] b = windowBounds(Z_ORDER.get(i));
            if (RenderUtils.isHovered(mx, my, b[0], b[1], b[2], b[3])) {
                return Z_ORDER.get(i);
            }
        }
        return null;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Light dim so live world / Title Screen shows right through behind panels
        ctx.fill(0, 0, this.width, this.height, 0x3A04060A);

        NeonClient neon = NeonClient.getInstance();
        if (neon == null) return;

        // Render windows bottom -> top; only the topmost window under the cursor gets hover effects
        ensureZOrder();
        hoverWindow = (activeModal == ModalType.NONE && draggingPanel == null && !draggingSearch)
                ? topWindowAt(mouseX, mouseY) : null;
        for (Object window : new ArrayList<>(Z_ORDER)) {
            if (window == SEARCH_WINDOW) {
                renderSearchPanel(ctx, mouseX, mouseY);
            } else {
                renderCategoryPanel(ctx, neon, (PanelState) window, mouseX, mouseY);
            }
        }

        // Bottom-center CONFIGS (+ HUD / FRIENDS) bar
        renderBottomBar(ctx, mouseX, mouseY);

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
    }

    private void renderCategoryPanel(DrawContext ctx, NeonClient neon, PanelState panel, int mouseX, int mouseY) {
        List<Module> modules = getFilteredModules(neon, panel.category);
        int contentH = modules.size() * ROW_HEIGHT;
        int bodyH = panel.collapsed ? 0 : Math.min(MAX_PANEL_BODY_HEIGHT, Math.max(ROW_HEIGHT, contentH));

        // Ambient shadow
        ctx.fill(panel.x + 2, panel.y + 2, panel.x + PANEL_WIDTH + 2, panel.y + HEADER_HEIGHT + bodyH + 2, 0x44000000);

        // Header
        ctx.fill(panel.x, panel.y, panel.x + PANEL_WIDTH, panel.y + HEADER_HEIGHT, BG_HEADER);
        String headerTitle = panel.category.getDisplayName().toUpperCase(Locale.ROOT);
        ctx.drawTextWithShadow(this.textRenderer, headerTitle, panel.x + 6, panel.y + 4, TEXT_PRIMARY);
        String caret = panel.collapsed ? "v" : "^";
        ctx.drawTextWithShadow(this.textRenderer, caret, panel.x + PANEL_WIDTH - 10, panel.y + 4, TEXT_MUTED);

        if (panel.collapsed) {
            RenderUtils.drawBorder(ctx, panel.x, panel.y, PANEL_WIDTH, HEADER_HEIGHT, BORDER_PANEL);
            return;
        }

        int bodyY = panel.y + HEADER_HEIGHT;
        ctx.fill(panel.x, bodyY, panel.x + PANEL_WIDTH, bodyY + bodyH, BG_PANEL);
        ctx.drawHorizontalLine(panel.x, panel.x + PANEL_WIDTH - 1, bodyY, BORDER_PANEL);
        RenderUtils.drawBorder(ctx, panel.x, panel.y, PANEL_WIDTH, HEADER_HEIGHT + bodyH, BORDER_PANEL);

        if (modules.isEmpty()) {
            ctx.drawTextWithShadow(this.textRenderer, "NONE", panel.x + 6, bodyY + 3, TEXT_MUTED);
            return;
        }

        int maxScroll = Math.max(0, contentH - bodyH);
        panel.scrollOffset = Math.max(0, Math.min(maxScroll, panel.scrollOffset));

        ctx.enableScissor(panel.x + 1, bodyY + 1, panel.x + PANEL_WIDTH - 1, bodyY + bodyH - 1);
        int curY = bodyY - panel.scrollOffset;

        for (Module mod : modules) {
            boolean hovered = activeModal == ModalType.NONE
                    && hoverWindow == panel
                    && RenderUtils.isHovered(mouseX, mouseY, panel.x, curY, PANEL_WIDTH, ROW_HEIGHT)
                    && RenderUtils.isHovered(mouseX, mouseY, panel.x, bodyY, PANEL_WIDTH, bodyH);

            if (mod.isEnabled()) {
                ctx.fill(panel.x + 1, curY, panel.x + PANEL_WIDTH - 1, curY + ROW_HEIGHT, ACCENT_BLUE_FILL);
                ctx.fill(panel.x + 1, curY, panel.x + 3, curY + ROW_HEIGHT, ACCENT_BLUE);
            } else if (hovered) {
                ctx.fill(panel.x + 1, curY, panel.x + PANEL_WIDTH - 1, curY + ROW_HEIGHT, BG_ROW_HOVER);
            }

            String upperName = formatModuleName(mod.getName());
            int maxTextW = PANEL_WIDTH - 26;
            String display = truncate(upperName, maxTextW);
            ctx.drawTextWithShadow(this.textRenderer, display, panel.x + 6, curY + 3,
                    mod.isEnabled() ? ACCENT_TEXT_ON : TEXT_PRIMARY);

            // Compact pill toggle switch on the right of each row
            drawToggleSwitch(ctx, panel.x + PANEL_WIDTH - 18, curY + 3, mod.isEnabled());

            curY += ROW_HEIGHT;
        }
        ctx.disableScissor();
    }

    private void renderSearchPanel(DrawContext ctx, int mouseX, int mouseY) {
        int h = HEADER_HEIGHT + 22;
        ctx.fill(searchPanelX + 2, searchPanelY + 2, searchPanelX + PANEL_WIDTH + 2, searchPanelY + h + 2, 0x44000000);
        ctx.fill(searchPanelX, searchPanelY, searchPanelX + PANEL_WIDTH, searchPanelY + HEADER_HEIGHT, BG_HEADER);
        ctx.drawTextWithShadow(this.textRenderer, "SEARCH", searchPanelX + 6, searchPanelY + 4, TEXT_PRIMARY);

        int bodyY = searchPanelY + HEADER_HEIGHT;
        ctx.fill(searchPanelX, bodyY, searchPanelX + PANEL_WIDTH, bodyY + 22, BG_PANEL);
        ctx.drawHorizontalLine(searchPanelX, searchPanelX + PANEL_WIDTH - 1, bodyY, BORDER_PANEL);
        RenderUtils.drawBorder(ctx, searchPanelX, searchPanelY, PANEL_WIDTH, h, BORDER_PANEL);

        int boxX = searchPanelX + 4;
        int boxY = bodyY + 4;
        int boxW = PANEL_WIDTH - 8;
        int boxH = 14;
        RenderUtils.drawBox(ctx, boxX, boxY, boxW, boxH, BG_INPUT, searchFocused ? ACCENT_BLUE : BORDER_PANEL);
        String txt = searchQuery.isEmpty() ? (searchFocused ? "_" : "") : searchQuery + (searchFocused ? "_" : "");
        ctx.drawTextWithShadow(this.textRenderer, truncate(txt, boxW - 6), boxX + 3, boxY + 3, TEXT_PRIMARY);
    }

    private void renderBottomBar(DrawContext ctx, int mouseX, int mouseY) {
        String[] labels = {"CONFIGS", "HUD", "FRIENDS", "MACROS", "PANIC"};
        int btnW = 54;
        int btnH = 15;
        int gap = 5;
        int totalW = labels.length * btnW + (labels.length - 1) * gap;
        int startX = (this.width - totalW) / 2;
        int y = this.height - 20;

        for (int i = 0; i < labels.length; i++) {
            int bx = startX + i * (btnW + gap);
            boolean hover = activeModal == ModalType.NONE && RenderUtils.isHovered(mouseX, mouseY, bx, y, btnW, btnH);
            RenderUtils.drawBox(ctx, bx, y, btnW, btnH, hover ? BG_HEADER : BG_PANEL, hover ? ACCENT_BLUE : BORDER_PANEL);
            int tw = this.textRenderer.getWidth(labels[i]);
            ctx.drawTextWithShadow(this.textRenderer, labels[i], bx + (btnW - tw) / 2, y + 4, TEXT_PRIMARY);
        }
    }

    private void drawToggleSwitch(DrawContext ctx, int x, int y, boolean on) {
        int trackW = 13;
        int trackH = 7;
        ctx.fill(x, y, x + trackW, y + trackH, on ? ACCENT_BLUE : TOGGLE_OFF_TRACK);
        int knobX = on ? (x + trackW - 6) : (x + 1);
        ctx.fill(knobX, y + 1, knobX + 5, y + trackH - 1, on ? 0xFFFFFFFF : TOGGLE_OFF_KNOB);
    }

    private void renderModuleSettingsModal(DrawContext ctx, Module mod, int mouseX, int mouseY) {
        ctx.fill(0, 0, this.width, this.height, 0x80020408);

        List<Setting<?>> visible = new ArrayList<>();
        for (Setting<?> s : mod.getSettings()) {
            if (s.isVisible()) visible.add(s);
        }

        int modalW = 260;
        int rowH = 17;
        int modalH = Math.min(22 + 16 + (visible.size() + 3) * rowH + 26, this.height - 24);
        int mx = (this.width - modalW) / 2;
        int my = (this.height - modalH) / 2;

        RenderUtils.drawBox(ctx, mx, my, modalW, modalH, BG_MODAL, ACCENT_BLUE);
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
        RenderUtils.drawBox(ctx, mx + modalW - btnW - 8, btnY, btnW, 15, dHover ? ACCENT_BLUE : BG_HEADER, ACCENT_BLUE);
        ctx.drawTextWithShadow(this.textRenderer, "DONE", mx + modalW - btnW + 10, btnY + 4, TEXT_PRIMARY);
    }

    private void renderModalToggleRow(DrawContext ctx, String label, boolean on, int x, int y, int w, int h, int mouseX, int mouseY) {
        boolean hover = RenderUtils.isHovered(mouseX, mouseY, x, y, w, h);
        ctx.fill(x, y, x + w, y + h - 1, hover ? BG_ROW_HOVER : BG_INPUT);
        ctx.drawTextWithShadow(this.textRenderer, label, x + 4, y + 4, TEXT_PRIMARY);
        drawToggleSwitch(ctx, x + w - 18, y + 5, on);
    }

    private void renderModalSettingRow(DrawContext ctx, Setting<?> setting, int x, int y, int w, int h, int mouseX, int mouseY) {
        boolean hover = RenderUtils.isHovered(mouseX, mouseY, x, y, w, h);
        ctx.fill(x, y, x + w, y + h - 1, hover ? BG_ROW_HOVER : BG_INPUT);

        String name = setting.getName().toUpperCase(Locale.ROOT);
        if (setting instanceof BooleanSetting boolSetting) {
            ctx.drawTextWithShadow(this.textRenderer, name, x + 4, y + 4, TEXT_PRIMARY);
            drawToggleSwitch(ctx, x + w - 18, y + 5, boolSetting.get());
        } else if (setting instanceof NumberSetting numSetting) {
            double pct = (numSetting.getMax() > numSetting.getMin())
                    ? (numSetting.get() - numSetting.getMin()) / (numSetting.getMax() - numSetting.getMin())
                    : 0.0;
            int barX = x + 96;
            int barW = w - 138;
            int barY = y + 7;
            ctx.fill(barX, barY, barX + barW, barY + 3, TOGGLE_OFF_TRACK);
            ctx.fill(barX, barY, barX + (int) Math.round(barW * pct), barY + 3, ACCENT_BLUE);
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
        ctx.fill(0, 0, this.width, this.height, 0x80020408);
        int w = 240, h = 200;
        int x = (this.width - w) / 2, y = (this.height - h) / 2;
        RenderUtils.drawBox(ctx, x, y, w, h, BG_MODAL, ACCENT_BLUE);
        ctx.fill(x + 1, y + 1, x + w - 1, y + 18, BG_HEADER);
        ctx.drawTextWithShadow(this.textRenderer, "CONFIGS (" + neon.getConfigManager().getActiveProfile() + ")", x + 8, y + 5, ACCENT_TEXT_ON);
        ctx.drawTextWithShadow(this.textRenderer, "X", x + w - 12, y + 5, TEXT_MUTED);

        int inY = y + 24;
        RenderUtils.drawBox(ctx, x + 8, inY, w - 70, 16, BG_INPUT, modalInputFocused ? ACCENT_BLUE : BORDER_PANEL);
        String txt = modalInput.isEmpty() ? (modalInputFocused ? "_" : "Profile name...") : modalInput + (modalInputFocused ? "_" : "");
        ctx.drawTextWithShadow(this.textRenderer, txt, x + 12, inY + 4, modalInput.isEmpty() && !modalInputFocused ? TEXT_MUTED : TEXT_PRIMARY);

        int saveX = x + w - 56;
        boolean sHover = RenderUtils.isHovered(mouseX, mouseY, saveX, inY, 48, 16);
        RenderUtils.drawBox(ctx, saveX, inY, 48, 16, sHover ? ACCENT_BLUE : BG_HEADER, ACCENT_BLUE);
        ctx.drawTextWithShadow(this.textRenderer, "SAVE", saveX + 12, inY + 4, TEXT_PRIMARY);

        int curY = inY + 22;
        for (String name : neon.getConfigManager().listProfiles()) {
            if (curY + 17 > y + h - 6) break;
            boolean active = name.equals(neon.getConfigManager().getActiveProfile());
            boolean hover = RenderUtils.isHovered(mouseX, mouseY, x + 8, curY, w - 16, 16);
            ctx.fill(x + 8, curY, x + w - 8, curY + 15, hover ? BG_ROW_HOVER : BG_INPUT);
            if (active) ctx.fill(x + 8, curY, x + 10, curY + 15, ACCENT_BLUE);
            ctx.drawTextWithShadow(this.textRenderer, name, x + 14, curY + 4, active ? ACCENT_TEXT_ON : TEXT_PRIMARY);
            ctx.drawTextWithShadow(this.textRenderer, active ? "ACTIVE" : "LOAD", x + w - 44, curY + 4, ACCENT_TEXT_ON);
            curY += 17;
        }
    }

    private void renderFriendsModal(DrawContext ctx, NeonClient neon, int mouseX, int mouseY) {
        ctx.fill(0, 0, this.width, this.height, 0x80020408);
        int w = 240, h = 200;
        int x = (this.width - w) / 2, y = (this.height - h) / 2;
        RenderUtils.drawBox(ctx, x, y, w, h, BG_MODAL, ACCENT_BLUE);
        ctx.fill(x + 1, y + 1, x + w - 1, y + 18, BG_HEADER);
        ctx.drawTextWithShadow(this.textRenderer, "FRIENDS (" + neon.getFriendManager().getFriends().size() + ")", x + 8, y + 5, ACCENT_TEXT_ON);
        ctx.drawTextWithShadow(this.textRenderer, "X", x + w - 12, y + 5, TEXT_MUTED);

        int inY = y + 24;
        RenderUtils.drawBox(ctx, x + 8, inY, w - 70, 16, BG_INPUT, modalInputFocused ? ACCENT_BLUE : BORDER_PANEL);
        String txt = modalInput.isEmpty() ? (modalInputFocused ? "_" : "Username...") : modalInput + (modalInputFocused ? "_" : "");
        ctx.drawTextWithShadow(this.textRenderer, txt, x + 12, inY + 4, modalInput.isEmpty() && !modalInputFocused ? TEXT_MUTED : TEXT_PRIMARY);

        int addX = x + w - 56;
        boolean aHover = RenderUtils.isHovered(mouseX, mouseY, addX, inY, 48, 16);
        RenderUtils.drawBox(ctx, addX, inY, 48, 16, aHover ? ACCENT_BLUE : BG_HEADER, ACCENT_BLUE);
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
        ctx.fill(0, 0, this.width, this.height, 0x80020408);
        int w = 310, h = 220;
        int x = (this.width - w) / 2, y = (this.height - h) / 2;
        List<MacroManager.Macro> macros = neon.getMacroManager().getMacros();

        RenderUtils.drawBox(ctx, x, y, w, h, BG_MODAL, ACCENT_BLUE);
        ctx.fill(x + 1, y + 1, x + w - 1, y + 18, BG_HEADER);
        ctx.drawTextWithShadow(this.textRenderer, "MACROS (" + macros.size() + ")", x + 8, y + 5, ACCENT_TEXT_ON);
        ctx.drawTextWithShadow(this.textRenderer, "X", x + w - 12, y + 5, TEXT_MUTED);

        int inY = y + 24;
        int inputW = w - 126;
        RenderUtils.drawBox(ctx, x + 8, inY, inputW, 16, BG_INPUT, modalInputFocused ? ACCENT_BLUE : BORDER_PANEL);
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
        RenderUtils.drawBox(ctx, addX, inY, 36, 16, aHover ? ACCENT_BLUE : BG_HEADER, ACCENT_BLUE);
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
        double mx = click.x();
        double my = click.y();
        int button = click.button();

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
        int startX = (this.width - totalW) / 2;
        int by = this.height - 20;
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

        // Windows: only the topmost window under the cursor receives the click, and is raised.
        Object top = topWindowAt(mx, my);
        if (top == null) {
            searchFocused = false;
            return super.mouseClicked(click, doubled);
        }
        bringToFront(top);

        if (top == SEARCH_WINDOW) {
            // Header drag or input focus
            if (RenderUtils.isHovered(mx, my, searchPanelX, searchPanelY, PANEL_WIDTH, HEADER_HEIGHT)) {
                if (button == 0) {
                    draggingSearch = true;
                    dragOffsetX = mx - searchPanelX;
                    dragOffsetY = my - searchPanelY;
                }
                return true;
            }
            searchFocused = true;
            return true;
        }
        searchFocused = false;

        PanelState panel = (PanelState) top;
        if (RenderUtils.isHovered(mx, my, panel.x, panel.y, PANEL_WIDTH, HEADER_HEIGHT)) {
            if (button == 0) {
                draggingPanel = panel;
                dragOffsetX = mx - panel.x;
                dragOffsetY = my - panel.y;
            } else if (button == 1) {
                panel.collapsed = !panel.collapsed;
            }
            return true;
        }

        List<Module> modules = getFilteredModules(neon, panel.category);
        int bodyY = panel.y + HEADER_HEIGHT;
        int curY = bodyY - panel.scrollOffset;
        for (Module mod : modules) {
            if (RenderUtils.isHovered(mx, my, panel.x, curY, PANEL_WIDTH, ROW_HEIGHT)) {
                if (button == 0) {
                    mod.toggle();
                    saveSoon();
                } else if (button == 1) {
                    editingModule = mod;
                    activeModal = ModalType.MODULE_SETTINGS;
                }
                return true;
            }
            curY += ROW_HEIGHT;
        }
        // Click landed on this window (empty body area): consume it so nothing below reacts.
        return true;
    }

    private boolean handleModuleModalClick(Module mod, double mx, double my, int button) {
        List<Setting<?>> visible = new ArrayList<>();
        for (Setting<?> s : mod.getSettings()) {
            if (s.isVisible()) visible.add(s);
        }

        int modalW = 260, rowH = 17;
        int modalH = Math.min(22 + 16 + (visible.size() + 3) * rowH + 26, this.height - 24);
        int x = (this.width - modalW) / 2;
        int y = (this.height - modalH) / 2;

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
        int x = (this.width - w) / 2, y = (this.height - h) / 2;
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
        int x = (this.width - w) / 2, y = (this.height - h) / 2;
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
        int x = (this.width - w) / 2, y = (this.height - h) / 2;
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
        if (setting instanceof BooleanSetting boolSetting) {
            boolSetting.toggle();
            saveSoon();
        } else if (setting instanceof NumberSetting numSetting) {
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
        if (draggingSlider != null) {
            updateSlider(click.x());
            return true;
        }
        if (draggingSearch) {
            searchPanelX = (int) Math.max(4, Math.min(this.width - PANEL_WIDTH - 4, click.x() - dragOffsetX));
            searchPanelY = (int) Math.max(4, Math.min(this.height - HEADER_HEIGHT - 24, click.y() - dragOffsetY));
            return true;
        }
        if (draggingPanel != null) {
            draggingPanel.x = (int) Math.max(4, Math.min(this.width - PANEL_WIDTH - 4, click.x() - dragOffsetX));
            draggingPanel.y = (int) Math.max(4, Math.min(this.height - HEADER_HEIGHT - 4, click.y() - dragOffsetY));
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (draggingSlider != null) {
            draggingSlider = null;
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

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (activeModal != ModalType.NONE) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        Object top = topWindowAt(mouseX, mouseY);
        if (top instanceof PanelState panel) {
            if (!panel.collapsed && mouseY >= panel.y + HEADER_HEIGHT) {
                panel.scrollOffset -= (int) Math.round(verticalAmount * 14.0);
            }
            return true;
        }
        if (top != null) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();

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
            ClickGuiModule guiMod = neon.getModuleManager().get(ClickGuiModule.class);
            if ((guiMod != null && guiMod.getKeybind().isBound()
                    && guiMod.getKeybind().inputType() == KeybindSetting.InputType.KEYBOARD
                    && guiMod.getKeybind().code() == key)
                    || key == GLFW.GLFW_KEY_RIGHT_SHIFT) {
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
        List<Module> out = new ArrayList<>();
        for (Module mod : all) {
            if (mod.getName().toLowerCase(Locale.ROOT).contains(q)
                    || formatModuleName(mod.getName()).toLowerCase(Locale.ROOT).contains(q)
                    || mod.getDescription().toLowerCase(Locale.ROOT).contains(q)) {
                out.add(mod);
            }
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
