package com.neonclient.ui.clickgui;

import com.neonclient.NeonClient;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.misc.ClickGuiModule;
import com.neonclient.module.impl.render.HudModule;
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
 * Meteor-Client-inspired ClickGUI featuring:
 * <ul>
 *   <li>Centered top navigation tabs ({@code Modules}, {@code HUD}, {@code Profiles}, {@code Friends})</li>
 *   <li>Clean dark-slate draggable category windows with accent headers and live search bar</li>
 *   <li>Centered Meteor-style Module Settings modal on right-click (with Active, Drawn, Keybind, and Reset)</li>
 * </ul>
 */
public class ClickGuiScreen extends Screen {
    private enum Tab {
        MODULES("Modules"),
        HUD("HUD"),
        PROFILES("Profiles"),
        FRIENDS("Friends");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    private static final int PANEL_WIDTH = 126;
    private static final int HEADER_HEIGHT = 18;
    private static final int ROW_HEIGHT = 16;
    private static final int MAX_PANEL_BODY_HEIGHT = 250;

    // Meteor-inspired dark slate palette
    private static final int BG_WINDOW = 0xEE141419;
    private static final int BG_ROW = 0xFF1A1A22;
    private static final int BG_ROW_HOVER = 0xFF252531;
    private static final int BG_INPUT = 0xFF101015;
    private static final int BORDER_SUBTLE = 0xFF2C2C38;
    private static final int DEFAULT_ACCENT = 0xFFFF3344;
    private static final int TEXT_PRIMARY = 0xFFF2F4F8;
    private static final int TEXT_SECONDARY = 0xFF9EA6B8;

    private static final int[] COLOR_PRESETS = {
            0xFFFF3344, 0xFF913DE8, 0xFF00E5FF, 0xFF00FF88, 0xFFFFAA00, 0xFFFFFFFF
    };

    private static final Map<Category, PanelState> PANEL_STATES = new EnumMap<>(Category.class);

    private final Screen parent;
    private final long openedAtNanos = System.nanoTime();

    private Tab activeTab = Tab.MODULES;
    private Module editingModule = null;

    private String searchQuery = "";
    private boolean searchFocused = false;
    private String inputBuffer = "";
    private boolean inputFocused = false;

    private PanelState draggingPanel;
    private double dragOffsetX;
    private double dragOffsetY;

    private NumberSetting draggingSlider;
    private int sliderX;
    private int sliderWidth;

    private Module listeningBindModule;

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
        if (PANEL_STATES.isEmpty()) {
            int totalCats = Category.values().length;
            int totalWidth = totalCats * PANEL_WIDTH + (totalCats - 1) * 8;
            int startX = Math.max(10, (this.width - totalWidth) / 2);
            int x = startX;
            int y = 58;
            for (Category cat : Category.values()) {
                if (x + PANEL_WIDTH > this.width - 10 && x > startX) {
                    x = 12;
                    y += 155;
                }
                PANEL_STATES.put(cat, new PanelState(cat, x, y));
                x += PANEL_WIDTH + 8;
            }
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private int getAccent(NeonClient neon) {
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        return hud != null ? hud.accentColor.get() : DEFAULT_ACCENT;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Subtle dark vignette backdrop
        ctx.fill(0, 0, this.width, this.height, 0x7A09090D);

        NeonClient neon = NeonClient.getInstance();
        if (neon == null) {
            return;
        }
        int accent = getAccent(neon);

        renderTopTabBar(ctx, accent, mouseX, mouseY);

        if (activeTab == Tab.MODULES) {
            renderSearchBar(ctx, accent);
            String hoveredTooltip = null;
            for (Category cat : Category.values()) {
                PanelState panel = PANEL_STATES.get(cat);
                if (panel == null) {
                    continue;
                }
                String tip = renderCategoryWindow(ctx, neon, panel, accent, mouseX, mouseY);
                if (tip != null && editingModule == null) {
                    hoveredTooltip = tip;
                }
            }
            if (editingModule != null) {
                renderModuleSettingsModal(ctx, editingModule, accent, mouseX, mouseY);
            } else if (hoveredTooltip != null && !hoveredTooltip.isBlank()) {
                renderTooltip(ctx, hoveredTooltip, accent, mouseX, mouseY);
            }
        } else if (activeTab == Tab.PROFILES) {
            renderProfilesTab(ctx, neon, accent, mouseX, mouseY);
        } else if (activeTab == Tab.FRIENDS) {
            renderFriendsTab(ctx, neon, accent, mouseX, mouseY);
        }
    }

    private void renderTopTabBar(DrawContext ctx, int accent, int mouseX, int mouseY) {
        // Left compact logo + brand
        RenderUtils.drawBox(ctx, 8, 6, 98, 20, BG_WINDOW, BORDER_SUBTLE);
        RenderUtils.drawLogo(ctx, 12, 9, 14);
        ctx.drawTextWithShadow(this.textRenderer, "Neon-Client", 31, 12, TEXT_PRIMARY);

        // Meteor-style centered tab strip
        int tabW = 66;
        int tabH = 20;
        Tab[] tabs = Tab.values();
        int totalW = tabs.length * tabW;
        int startX = (this.width - totalW) / 2;
        int y = 6;

        RenderUtils.drawBox(ctx, startX - 1, y - 1, totalW + 2, tabH + 2, BG_WINDOW, BORDER_SUBTLE);
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            int tx = startX + i * tabW;
            boolean selected = (t == activeTab);
            boolean hover = RenderUtils.isHovered(mouseX, mouseY, tx, y, tabW, tabH);
            int bg = selected ? accent : (hover ? BG_ROW_HOVER : BG_ROW);
            ctx.fill(tx, y, tx + tabW, y + tabH, bg);
            if (i > 0) {
                ctx.drawVerticalLine(tx, y, y + tabH - 1, BORDER_SUBTLE);
            }
            int tw = this.textRenderer.getWidth(t.label);
            ctx.drawTextWithShadow(this.textRenderer, t.label, tx + (tabW - tw) / 2, y + 6, TEXT_PRIMARY);
        }

        // Right "Panic" (Disable All) button
        int panicW = 68;
        int panicX = this.width - panicW - 8;
        boolean pHover = RenderUtils.isHovered(mouseX, mouseY, panicX, 6, panicW, 20);
        RenderUtils.drawBox(ctx, panicX, 6, panicW, 20, pHover ? BG_ROW_HOVER : BG_WINDOW, pHover ? accent : BORDER_SUBTLE);
        String pLabel = "Disable All";
        int pw = this.textRenderer.getWidth(pLabel);
        ctx.drawTextWithShadow(this.textRenderer, pLabel, panicX + (panicW - pw) / 2, 12, TEXT_PRIMARY);
    }

    private void renderSearchBar(DrawContext ctx, int accent) {
        int searchW = 210;
        int searchH = 18;
        int searchX = (this.width - searchW) / 2;
        int searchY = 32;
        RenderUtils.drawBox(ctx, searchX, searchY, searchW, searchH, BG_INPUT, searchFocused ? accent : BORDER_SUBTLE);
        String display = searchQuery.isEmpty()
                ? (searchFocused ? "_" : "Search modules...")
                : searchQuery + (searchFocused ? "_" : "");
        ctx.drawTextWithShadow(this.textRenderer, display, searchX + 6, searchY + 5,
                searchQuery.isEmpty() && !searchFocused ? TEXT_SECONDARY : TEXT_PRIMARY);
    }

    private String renderCategoryWindow(DrawContext ctx, NeonClient neon, PanelState panel, int accent, int mouseX, int mouseY) {
        List<Module> modules = getFilteredModules(neon, panel.category);
        String tooltip = null;

        int contentHeight = modules.size() * ROW_HEIGHT;
        int bodyHeight = panel.collapsed ? 0 : Math.min(MAX_PANEL_BODY_HEIGHT, Math.max(ROW_HEIGHT, contentHeight));

        // Solid Meteor accent header
        ctx.fill(panel.x, panel.y, panel.x + PANEL_WIDTH, panel.y + HEADER_HEIGHT, accent);
        String title = panel.category.getDisplayName();
        int titleW = this.textRenderer.getWidth(title);
        ctx.drawTextWithShadow(this.textRenderer, title, panel.x + (PANEL_WIDTH - titleW) / 2, panel.y + 5, 0xFFFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, panel.collapsed ? "+" : "-", panel.x + PANEL_WIDTH - 10, panel.y + 5, 0xFFE8E8E8);

        if (panel.collapsed) {
            RenderUtils.drawBorder(ctx, panel.x, panel.y, PANEL_WIDTH, HEADER_HEIGHT, BORDER_SUBTLE);
            return null;
        }

        int bodyY = panel.y + HEADER_HEIGHT;
        RenderUtils.drawBox(ctx, panel.x, bodyY, PANEL_WIDTH, bodyHeight, BG_WINDOW, BORDER_SUBTLE);

        if (modules.isEmpty()) {
            ctx.drawTextWithShadow(this.textRenderer, "No matches", panel.x + 8, bodyY + 4, TEXT_SECONDARY);
            return null;
        }

        int maxScroll = Math.max(0, contentHeight - bodyHeight);
        panel.scrollOffset = Math.max(0, Math.min(maxScroll, panel.scrollOffset));

        ctx.enableScissor(panel.x + 1, bodyY + 1, panel.x + PANEL_WIDTH - 1, bodyY + bodyHeight - 1);
        int curY = bodyY - panel.scrollOffset;

        for (Module mod : modules) {
            boolean hovered = editingModule == null
                    && RenderUtils.isHovered(mouseX, mouseY, panel.x, curY, PANEL_WIDTH, ROW_HEIGHT)
                    && RenderUtils.isHovered(mouseX, mouseY, panel.x, bodyY, PANEL_WIDTH, bodyHeight);

            int rowBg = hovered ? BG_ROW_HOVER : BG_ROW;
            ctx.fill(panel.x + 1, curY, panel.x + PANEL_WIDTH - 1, curY + ROW_HEIGHT, rowBg);
            if (mod.isEnabled()) {
                int activeFill = (accent & 0x00FFFFFF) | 0x45000000;
                ctx.fill(panel.x + 1, curY, panel.x + PANEL_WIDTH - 1, curY + ROW_HEIGHT, activeFill);
                ctx.fill(panel.x + 1, curY, panel.x + 3, curY + ROW_HEIGHT, accent);
            }

            ctx.drawTextWithShadow(this.textRenderer, mod.getName(), panel.x + 7, curY + 4,
                    mod.isEnabled() ? 0xFFFFFFFF : TEXT_SECONDARY);

            // Meteor-style subtle settings dots on right
            if (!mod.getSettings().isEmpty()) {
                ctx.drawTextWithShadow(this.textRenderer, "...", panel.x + PANEL_WIDTH - 14, curY + 4, TEXT_SECONDARY);
            }

            if (hovered) {
                tooltip = mod.getDescription() + " (Right-click for settings)";
            }
            curY += ROW_HEIGHT;
        }

        ctx.disableScissor();
        return tooltip;
    }

    private void renderModuleSettingsModal(DrawContext ctx, Module mod, int accent, int mouseX, int mouseY) {
        // Dim background behind modal
        ctx.fill(0, 0, this.width, this.height, 0x88000000);

        List<Setting<?>> visibleSettings = new ArrayList<>();
        for (Setting<?> s : mod.getSettings()) {
            if (s.isVisible()) {
                visibleSettings.add(s);
            }
        }

        int modalW = 260;
        int rowH = 18;
        // Header + description + settings + keybind + active + drawn + footer
        int modalH = 22 + 18 + (visibleSettings.size() + 3) * rowH + 28;
        modalH = Math.min(modalH, this.height - 30);
        int mx = (this.width - modalW) / 2;
        int my = (this.height - modalH) / 2;

        RenderUtils.drawBox(ctx, mx, my, modalW, modalH, BG_WINDOW, accent);
        // Header
        ctx.fill(mx, my, mx + modalW, my + 20, accent);
        ctx.drawTextWithShadow(this.textRenderer, mod.getName(), mx + 8, my + 6, 0xFFFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, "X", mx + modalW - 12, my + 6, 0xFFFFFFFF);

        // Description
        int curY = my + 24;
        ctx.drawTextWithShadow(this.textRenderer, mod.getDescription(), mx + 8, curY, TEXT_SECONDARY);
        curY += 14;
        ctx.drawHorizontalLine(mx + 6, mx + modalW - 7, curY, BORDER_SUBTLE);
        curY += 4;

        // Visible module settings
        for (Setting<?> setting : visibleSettings) {
            renderModalSettingRow(ctx, setting, mx + 8, curY, modalW - 16, rowH, accent, mouseX, mouseY);
            curY += rowH;
        }

        // Built-in Keybind row
        boolean bindHover = RenderUtils.isHovered(mouseX, mouseY, mx + 8, curY, modalW - 16, rowH);
        ctx.fill(mx + 8, curY, mx + modalW - 8, curY + rowH - 1, bindHover ? BG_ROW_HOVER : BG_ROW);
        String bindVal = listeningBindModule == mod
                ? "[Press Key...]"
                : KeyNameUtils.formatBind(mod.getKeybind()) + " (" + mod.getKeybind().mode().name() + ")";
        ctx.drawTextWithShadow(this.textRenderer, "Keybind", mx + 12, curY + 5, TEXT_PRIMARY);
        int bw = this.textRenderer.getWidth(bindVal);
        ctx.drawTextWithShadow(this.textRenderer, bindVal, mx + modalW - 12 - bw, curY + 5, accent);
        curY += rowH;

        // Active checkbox
        renderModalToggleRow(ctx, "Active", mod.isEnabled(), mx + 8, curY, modalW - 16, rowH, accent, mouseX, mouseY);
        curY += rowH;

        // Drawn (ArrayList visibility) checkbox
        renderModalToggleRow(ctx, "Visible in ArrayList", mod.isDrawn(), mx + 8, curY, modalW - 16, rowH, accent, mouseX, mouseY);

        // Footer buttons: Reset & Back
        int btnY = my + modalH - 22;
        int btnW = 64;
        boolean resetHover = RenderUtils.isHovered(mouseX, mouseY, mx + 8, btnY, btnW, 16);
        RenderUtils.drawBox(ctx, mx + 8, btnY, btnW, 16, resetHover ? BG_ROW_HOVER : BG_ROW, BORDER_SUBTLE);
        ctx.drawTextWithShadow(this.textRenderer, "Reset", mx + 24, btnY + 4, TEXT_PRIMARY);

        boolean backHover = RenderUtils.isHovered(mouseX, mouseY, mx + modalW - btnW - 8, btnY, btnW, 16);
        RenderUtils.drawBox(ctx, mx + modalW - btnW - 8, btnY, btnW, 16, backHover ? accent : BG_ROW, BORDER_SUBTLE);
        ctx.drawTextWithShadow(this.textRenderer, "Back", mx + modalW - btnW + 12, btnY + 4, TEXT_PRIMARY);
    }

    private void renderModalToggleRow(DrawContext ctx, String label, boolean state, int x, int y, int w, int h, int accent, int mouseX, int mouseY) {
        boolean hover = RenderUtils.isHovered(mouseX, mouseY, x, y, w, h);
        ctx.fill(x, y, x + w, y + h - 1, hover ? BG_ROW_HOVER : BG_ROW);
        ctx.drawTextWithShadow(this.textRenderer, label, x + 4, y + 5, TEXT_PRIMARY);
        RenderUtils.drawBox(ctx, x + w - 14, y + 4, 10, 10, state ? accent : BG_INPUT, BORDER_SUBTLE);
    }

    private void renderModalSettingRow(DrawContext ctx, Setting<?> setting, int x, int y, int w, int h, int accent, int mouseX, int mouseY) {
        boolean hover = RenderUtils.isHovered(mouseX, mouseY, x, y, w, h);
        ctx.fill(x, y, x + w, y + h - 1, hover ? BG_ROW_HOVER : BG_ROW);

        if (setting instanceof BooleanSetting boolSetting) {
            ctx.drawTextWithShadow(this.textRenderer, boolSetting.getName(), x + 4, y + 5, TEXT_PRIMARY);
            RenderUtils.drawBox(ctx, x + w - 14, y + 4, 10, 10, boolSetting.get() ? accent : BG_INPUT, BORDER_SUBTLE);
        } else if (setting instanceof NumberSetting numSetting) {
            double pct = (numSetting.getMax() > numSetting.getMin())
                    ? (numSetting.get() - numSetting.getMin()) / (numSetting.getMax() - numSetting.getMin())
                    : 0.0;
            int barX = x + 95;
            int barW = w - 135;
            int barY = y + 7;
            ctx.fill(barX, barY, barX + barW, barY + 4, BG_INPUT);
            int fillW = (int) Math.round(barW * pct);
            ctx.fill(barX, barY, barX + fillW, barY + 4, accent);
            ctx.drawTextWithShadow(this.textRenderer, numSetting.getName(), x + 4, y + 5, TEXT_PRIMARY);
            String val = String.format(Locale.ROOT, "%.2f", numSetting.get()).replaceAll("\\.?0+$", "");
            int vw = this.textRenderer.getWidth(val);
            ctx.drawTextWithShadow(this.textRenderer, val, x + w - vw - 4, y + 5, TEXT_SECONDARY);
        } else if (setting instanceof EnumSetting<?> enumSetting) {
            ctx.drawTextWithShadow(this.textRenderer, enumSetting.getName(), x + 4, y + 5, TEXT_PRIMARY);
            String val = enumSetting.get().name();
            int vw = this.textRenderer.getWidth(val);
            ctx.drawTextWithShadow(this.textRenderer, val, x + w - vw - 4, y + 5, accent);
        } else if (setting instanceof ColorSetting colorSetting) {
            ctx.drawTextWithShadow(this.textRenderer, colorSetting.getName(), x + 4, y + 5, TEXT_PRIMARY);
            RenderUtils.drawBox(ctx, x + w - 18, y + 4, 14, 10, colorSetting.get(), BORDER_SUBTLE);
        } else if (setting instanceof BlockListSetting listSetting) {
            ctx.drawTextWithShadow(this.textRenderer, listSetting.getName() + " (" + listSetting.get().size() + " blocks)", x + 4, y + 5, TEXT_SECONDARY);
        }
    }

    private void renderProfilesTab(DrawContext ctx, NeonClient neon, int accent, int mouseX, int mouseY) {
        int w = 260;
        int h = 220;
        int x = (this.width - w) / 2;
        int y = 44;

        RenderUtils.drawBox(ctx, x, y, w, h, BG_WINDOW, BORDER_SUBTLE);
        ctx.fill(x, y, x + w, y + 18, accent);
        ctx.drawTextWithShadow(this.textRenderer, "Profiles  (Active: " + neon.getConfigManager().getActiveProfile() + ")", x + 8, y + 5, 0xFFFFFFFF);

        // New profile input + Save button
        int inY = y + 24;
        RenderUtils.drawBox(ctx, x + 8, inY, w - 76, 18, BG_INPUT, inputFocused ? accent : BORDER_SUBTLE);
        String txt = inputBuffer.isEmpty() ? (inputFocused ? "_" : "New profile name...") : inputBuffer + (inputFocused ? "_" : "");
        ctx.drawTextWithShadow(this.textRenderer, txt, x + 13, inY + 5, inputBuffer.isEmpty() && !inputFocused ? TEXT_SECONDARY : TEXT_PRIMARY);

        int saveX = x + w - 62;
        boolean saveHover = RenderUtils.isHovered(mouseX, mouseY, saveX, inY, 54, 18);
        RenderUtils.drawBox(ctx, saveX, inY, 54, 18, saveHover ? accent : BG_ROW, BORDER_SUBTLE);
        ctx.drawTextWithShadow(this.textRenderer, "Save", saveX + 14, inY + 5, TEXT_PRIMARY);

        List<String> profiles = neon.getConfigManager().listProfiles();
        int curY = inY + 24;
        for (String name : profiles) {
            if (curY + 18 > y + h - 6) break;
            boolean active = name.equals(neon.getConfigManager().getActiveProfile());
            boolean hover = RenderUtils.isHovered(mouseX, mouseY, x + 8, curY, w - 16, 17);
            ctx.fill(x + 8, curY, x + w - 8, curY + 16, hover ? BG_ROW_HOVER : BG_ROW);
            if (active) {
                ctx.fill(x + 8, curY, x + 10, curY + 16, accent);
            }
            ctx.drawTextWithShadow(this.textRenderer, name, x + 14, curY + 4, active ? 0xFFFFFFFF : TEXT_SECONDARY);
            ctx.drawTextWithShadow(this.textRenderer, "Load", x + w - 42, curY + 4, accent);
            curY += 18;
        }
    }

    private void renderFriendsTab(DrawContext ctx, NeonClient neon, int accent, int mouseX, int mouseY) {
        int w = 260;
        int h = 220;
        int x = (this.width - w) / 2;
        int y = 44;

        RenderUtils.drawBox(ctx, x, y, w, h, BG_WINDOW, BORDER_SUBTLE);
        ctx.fill(x, y, x + w, y + 18, accent);
        ctx.drawTextWithShadow(this.textRenderer, "Friends  (" + neon.getFriendManager().getFriends().size() + ")", x + 8, y + 5, 0xFFFFFFFF);

        int inY = y + 24;
        RenderUtils.drawBox(ctx, x + 8, inY, w - 76, 18, BG_INPUT, inputFocused ? accent : BORDER_SUBTLE);
        String txt = inputBuffer.isEmpty() ? (inputFocused ? "_" : "Player name...") : inputBuffer + (inputFocused ? "_" : "");
        ctx.drawTextWithShadow(this.textRenderer, txt, x + 13, inY + 5, inputBuffer.isEmpty() && !inputFocused ? TEXT_SECONDARY : TEXT_PRIMARY);

        int addX = x + w - 62;
        boolean addHover = RenderUtils.isHovered(mouseX, mouseY, addX, inY, 54, 18);
        RenderUtils.drawBox(ctx, addX, inY, 54, 18, addHover ? accent : BG_ROW, BORDER_SUBTLE);
        ctx.drawTextWithShadow(this.textRenderer, "Add", addX + 18, inY + 5, TEXT_PRIMARY);

        int curY = inY + 24;
        for (String friend : neon.getFriendManager().getFriends()) {
            if (curY + 18 > y + h - 6) break;
            boolean hover = RenderUtils.isHovered(mouseX, mouseY, x + 8, curY, w - 16, 17);
            ctx.fill(x + 8, curY, x + w - 8, curY + 16, hover ? BG_ROW_HOVER : BG_ROW);
            ctx.drawTextWithShadow(this.textRenderer, friend, x + 14, curY + 4, 0xFF00FF88);
            ctx.drawTextWithShadow(this.textRenderer, "Remove", x + w - 48, curY + 4, accent);
            curY += 18;
        }
    }

    private void renderTooltip(DrawContext ctx, String text, int accent, int mouseX, int mouseY) {
        int pad = 5;
        int w = this.textRenderer.getWidth(text) + pad * 2;
        int h = 15;
        int tx = Math.min(mouseX + 10, this.width - w - 4);
        int ty = Math.min(mouseY + 12, this.height - h - 4);
        RenderUtils.drawBox(ctx, tx, ty, w, h, BG_WINDOW, accent);
        ctx.drawTextWithShadow(this.textRenderer, text, tx + pad, ty + 4, TEXT_PRIMARY);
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

        NeonClient neon = NeonClient.getInstance();
        if (neon == null) {
            return super.mouseClicked(click, doubled);
        }

        // Top tab strip
        int tabW = 66;
        Tab[] tabs = Tab.values();
        int totalW = tabs.length * tabW;
        int startX = (this.width - totalW) / 2;
        if (button == 0 && RenderUtils.isHovered(mx, my, startX, 6, totalW, 20)) {
            int idx = (int) ((mx - startX) / tabW);
            if (idx >= 0 && idx < tabs.length) {
                Tab chosen = tabs[idx];
                if (chosen == Tab.HUD) {
                    if (this.client != null) {
                        this.client.setScreen(new HudEditorScreen(this));
                    }
                    return true;
                }
                activeTab = chosen;
                editingModule = null;
                inputBuffer = "";
                inputFocused = false;
                return true;
            }
        }

        // Top-right Disable All button
        int panicW = 68;
        int panicX = this.width - panicW - 8;
        if (button == 0 && RenderUtils.isHovered(mx, my, panicX, 6, panicW, 20)) {
            neon.getModuleManager().disableAll();
            saveSoon();
            return true;
        }

        if (activeTab == Tab.PROFILES) {
            return handleProfilesClick(neon, mx, my, button);
        }
        if (activeTab == Tab.FRIENDS) {
            return handleFriendsClick(neon, mx, my, button);
        }

        // Modal click handling when a module's settings modal is open
        if (editingModule != null) {
            return handleModalClick(editingModule, mx, my, button);
        }

        // Search bar
        int searchW = 210;
        int searchX = (this.width - searchW) / 2;
        if (RenderUtils.isHovered(mx, my, searchX, 32, searchW, 18)) {
            searchFocused = true;
            return true;
        }
        searchFocused = false;

        // Category windows
        for (Category cat : Category.values()) {
            PanelState panel = PANEL_STATES.get(cat);
            if (panel == null) continue;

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

            if (panel.collapsed) continue;

            List<Module> modules = getFilteredModules(neon, panel.category);
            int bodyHeight = Math.min(MAX_PANEL_BODY_HEIGHT, Math.max(ROW_HEIGHT, modules.size() * ROW_HEIGHT));
            int bodyY = panel.y + HEADER_HEIGHT;

            if (!RenderUtils.isHovered(mx, my, panel.x, bodyY, PANEL_WIDTH, bodyHeight)) continue;

            int curY = bodyY - panel.scrollOffset;
            for (Module mod : modules) {
                if (RenderUtils.isHovered(mx, my, panel.x, curY, PANEL_WIDTH, ROW_HEIGHT)) {
                    if (button == 0) {
                        mod.toggle();
                        saveSoon();
                    } else if (button == 1) {
                        editingModule = mod;
                    }
                    return true;
                }
                curY += ROW_HEIGHT;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    private boolean handleModalClick(Module mod, double mx, double my, int button) {
        List<Setting<?>> visibleSettings = new ArrayList<>();
        for (Setting<?> s : mod.getSettings()) {
            if (s.isVisible()) visibleSettings.add(s);
        }

        int modalW = 260;
        int rowH = 18;
        int modalH = Math.min(22 + 18 + (visibleSettings.size() + 3) * rowH + 28, this.height - 30);
        int x = (this.width - modalW) / 2;
        int y = (this.height - modalH) / 2;

        // Clicking outside modal closes it
        if (!RenderUtils.isHovered(mx, my, x, y, modalW, modalH)) {
            editingModule = null;
            return true;
        }
        // Top-right X button
        if (button == 0 && RenderUtils.isHovered(mx, my, x + modalW - 18, y, 18, 20)) {
            editingModule = null;
            return true;
        }

        // Footer buttons
        int btnY = y + modalH - 22;
        int btnW = 64;
        if (button == 0 && RenderUtils.isHovered(mx, my, x + 8, btnY, btnW, 16)) {
            for (Setting<?> s : mod.getSettings()) s.reset();
            saveSoon();
            return true;
        }
        if (button == 0 && RenderUtils.isHovered(mx, my, x + modalW - btnW - 8, btnY, btnW, 16)) {
            editingModule = null;
            return true;
        }

        int curY = y + 42;
        for (Setting<?> setting : visibleSettings) {
            if (RenderUtils.isHovered(mx, my, x + 8, curY, modalW - 16, rowH)) {
                handleSettingClick(setting, x + 8 + 95, (modalW - 16) - 135, mx, button);
                return true;
            }
            curY += rowH;
        }

        // Keybind row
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

        // Active row
        if (button == 0 && RenderUtils.isHovered(mx, my, x + 8, curY, modalW - 16, rowH)) {
            mod.toggle();
            saveSoon();
            return true;
        }
        curY += rowH;

        // Drawn row
        if (button == 0 && RenderUtils.isHovered(mx, my, x + 8, curY, modalW - 16, rowH)) {
            mod.setDrawn(!mod.isDrawn());
            saveSoon();
            return true;
        }
        return true;
    }

    private boolean handleProfilesClick(NeonClient neon, double mx, double my, int button) {
        if (button != 0) return true;
        int w = 260;
        int x = (this.width - w) / 2;
        int y = 44;
        int inY = y + 24;

        if (RenderUtils.isHovered(mx, my, x + 8, inY, w - 76, 18)) {
            inputFocused = true;
            return true;
        }
        inputFocused = false;

        int saveX = x + w - 62;
        if (RenderUtils.isHovered(mx, my, saveX, inY, 54, 18)) {
            String target = inputBuffer.isBlank() ? neon.getConfigManager().getActiveProfile() : inputBuffer.trim();
            neon.getConfigManager().saveProfile(target);
            inputBuffer = "";
            return true;
        }

        int curY = inY + 24;
        for (String name : neon.getConfigManager().listProfiles()) {
            if (RenderUtils.isHovered(mx, my, x + 8, curY, w - 16, 17)) {
                neon.getConfigManager().loadProfile(name);
                return true;
            }
            curY += 18;
        }
        return true;
    }

    private boolean handleFriendsClick(NeonClient neon, double mx, double my, int button) {
        if (button != 0) return true;
        int w = 260;
        int x = (this.width - w) / 2;
        int y = 44;
        int inY = y + 24;

        if (RenderUtils.isHovered(mx, my, x + 8, inY, w - 76, 18)) {
            inputFocused = true;
            return true;
        }
        inputFocused = false;

        int addX = x + w - 62;
        if (RenderUtils.isHovered(mx, my, addX, inY, 54, 18) && !inputBuffer.isBlank()) {
            neon.getFriendManager().add(inputBuffer.trim());
            inputBuffer = "";
            saveSoon();
            return true;
        }

        int curY = inY + 24;
        for (String friend : new ArrayList<>(neon.getFriendManager().getFriends())) {
            if (RenderUtils.isHovered(mx, my, x + 8, curY, w - 16, 17)) {
                neon.getFriendManager().remove(friend);
                saveSoon();
                return true;
            }
            curY += 18;
        }
        return true;
    }

    private void handleSettingClick(Setting<?> setting, int barX, int barW, double mouseX, int button) {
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
        double value = draggingSlider.getMin() + pct * (draggingSlider.getMax() - draggingSlider.getMin());
        draggingSlider.set(value);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (draggingSlider != null) {
            updateSlider(click.x());
            return true;
        }
        if (draggingPanel != null) {
            draggingPanel.x = (int) Math.max(4, Math.min(this.width - PANEL_WIDTH - 4, click.x() - dragOffsetX));
            draggingPanel.y = (int) Math.max(54, Math.min(this.height - HEADER_HEIGHT - 4, click.y() - dragOffsetY));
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
        if (draggingPanel != null) {
            draggingPanel = null;
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (editingModule != null || activeTab != Tab.MODULES) {
            return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        }
        for (PanelState panel : PANEL_STATES.values()) {
            if (panel.collapsed) continue;
            if (RenderUtils.isHovered(mouseX, mouseY, panel.x, panel.y + HEADER_HEIGHT, PANEL_WIDTH, MAX_PANEL_BODY_HEIGHT)) {
                panel.scrollOffset -= (int) Math.round(verticalAmount * 14.0);
                return true;
            }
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
            if (editingModule != null) {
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
            if ((activeTab == Tab.PROFILES || activeTab == Tab.FRIENDS) && !inputBuffer.isEmpty()) {
                inputBuffer = inputBuffer.substring(0, inputBuffer.length() - 1);
                return true;
            }
            if (activeTab == Tab.MODULES && !searchQuery.isEmpty()) {
                searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                return true;
            }
        }

        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (listeningBindModule != null) return true;
        if (input.isValidChar()) {
            if (activeTab == Tab.PROFILES || activeTab == Tab.FRIENDS) {
                inputFocused = true;
                inputBuffer += input.asString();
                return true;
            }
            if (activeTab == Tab.MODULES && editingModule == null) {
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
        if (neon != null) {
            neon.getConfigManager().save();
        }
        if (this.client != null) {
            this.client.setScreen(parent);
        }
    }

    private void saveSoon() {
        NeonClient neon = NeonClient.getInstance();
        if (neon != null) {
            neon.getConfigManager().scheduleSave();
        }
    }

    private List<Module> getFilteredModules(NeonClient neon, Category category) {
        List<Module> all = neon.getModuleManager().getByCategory(category);
        if (searchQuery.isBlank()) return all;
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        List<Module> filtered = new ArrayList<>();
        for (Module mod : all) {
            if (mod.getName().toLowerCase(Locale.ROOT).contains(q)
                    || mod.getDescription().toLowerCase(Locale.ROOT).contains(q)) {
                filtered.add(mod);
            }
        }
        return filtered;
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
