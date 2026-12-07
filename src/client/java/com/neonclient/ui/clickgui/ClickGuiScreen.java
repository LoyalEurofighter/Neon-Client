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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Liquid Glass 2D {@link DrawContext} ClickGUI with the Neon-Client logo, live search bar,
 * draggable category panels, ON/OFF toggle pills, scissor-clipped scrolling, setting widgets,
 * tooltips, Disable All button, and HUD Editor shortcut.
 */
public class ClickGuiScreen extends Screen {
    private static final int PANEL_WIDTH = 132;
    private static final int HEADER_HEIGHT = 18;
    private static final int ROW_HEIGHT = 16;
    private static final int MAX_PANEL_BODY_HEIGHT = 240;

    private static final int COLOR_ROW_HOVER = 0x55FFFFFF;
    private static final int COLOR_ROW_ENABLED = 0x44FF3344;
    private static final int COLOR_SETTING_BG = 0x660A0D14;
    private static final int COLOR_BORDER = 0x55FFFFFF;
    private static final int DEFAULT_ACCENT = 0xFFFF3344;
    private static final int COLOR_TEXT = 0xFFF5F8FC;
    private static final int COLOR_TEXT_DIM = 0xFFADB8C8;

    private static final int[] COLOR_PRESETS = {
            0xFFFF3344, 0xFF00E5FF, 0xFF00FF88, 0xFFFFAA00, 0xFFBB66FF, 0xFFFFFFFF
    };

    private static final Map<Category, PanelState> PANEL_STATES = new EnumMap<>(Category.class);
    private static final Set<String> EXPANDED_MODULES = new HashSet<>();

    private final Screen parent;
    private final long openedAtNanos = System.nanoTime();
    private String searchQuery = "";
    private boolean searchFocused = false;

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
        super(Text.literal("Neon-Client Modules"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        if (PANEL_STATES.isEmpty()) {
            int startX = 12;
            int y = 40;
            int x = startX;
            for (Category cat : Category.values()) {
                if (x + PANEL_WIDTH > this.width - 10 && x > startX) {
                    x = startX;
                    y += 148;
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
        ctx.fill(0, 0, this.width, this.height, 0x5806080E);

        NeonClient neon = NeonClient.getInstance();
        if (neon == null) {
            return;
        }
        int accent = getAccent(neon);

        renderTopBar(ctx, neon, accent, mouseX, mouseY);

        String hoveredTooltip = null;
        for (Category cat : Category.values()) {
            PanelState panel = PANEL_STATES.get(cat);
            if (panel == null) {
                continue;
            }
            String tip = renderPanel(ctx, neon, panel, accent, mouseX, mouseY);
            if (tip != null) {
                hoveredTooltip = tip;
            }
        }

        if (hoveredTooltip != null && !hoveredTooltip.isBlank()) {
            renderTooltip(ctx, hoveredTooltip, accent, mouseX, mouseY);
        }
    }

    private void renderTopBar(DrawContext ctx, NeonClient neon, int accent, int mouseX, int mouseY) {
        // Left Logo Brand Pill
        int brandW = 104;
        RenderUtils.drawLiquidGlassAccent(ctx, 12, 8, brandW, 22, accent, false);
        RenderUtils.drawLogo(ctx, 17, 11, 16);
        ctx.drawTextWithShadow(this.textRenderer, "Neon-Client", 38, 15, COLOR_TEXT);

        // Center Search Bar
        int searchW = 190;
        int searchH = 22;
        int searchX = (this.width - searchW) / 2;
        int searchY = 8;
        RenderUtils.drawLiquidGlass(ctx, searchX, searchY, searchW, searchH, searchFocused ? accent : 0x44FFFFFF);
        if (searchFocused) {
            RenderUtils.drawBorder(ctx, searchX, searchY, searchW, searchH, accent);
        }

        String display = searchQuery.isEmpty()
                ? (searchFocused ? "_" : "Search modules...")
                : searchQuery + (searchFocused ? "_" : "");
        int textColor = searchQuery.isEmpty() && !searchFocused ? COLOR_TEXT_DIM : COLOR_TEXT;
        ctx.drawTextWithShadow(this.textRenderer, display, searchX + 8, searchY + 7, textColor);

        // Right Buttons: "Disable All" + "HUD Editor"
        int hudBtnW = 72;
        int hudBtnX = this.width - hudBtnW - 12;
        boolean hudHover = RenderUtils.isHovered(mouseX, mouseY, hudBtnX, 8, hudBtnW, 22);
        RenderUtils.drawLiquidGlass(ctx, hudBtnX, 8, hudBtnW, 22, hudHover ? accent : 0x33FFFFFF);
        if (hudHover) {
            RenderUtils.drawBorder(ctx, hudBtnX, 8, hudBtnW, 22, accent);
        }
        ctx.drawTextWithShadow(this.textRenderer, "HUD Editor", hudBtnX + 8, 15, COLOR_TEXT);

        int offBtnW = 68;
        int offBtnX = hudBtnX - offBtnW - 6;
        boolean offHover = RenderUtils.isHovered(mouseX, mouseY, offBtnX, 8, offBtnW, 22);
        RenderUtils.drawLiquidGlass(ctx, offBtnX, 8, offBtnW, 22, offHover ? accent : 0x33FFFFFF);
        if (offHover) {
            RenderUtils.drawBorder(ctx, offBtnX, 8, offBtnW, 22, accent);
        }
        ctx.drawTextWithShadow(this.textRenderer, "Disable All", offBtnX + 7, 15, COLOR_TEXT);
    }

    private String renderPanel(DrawContext ctx, NeonClient neon, PanelState panel, int accent, int mouseX, int mouseY) {
        List<Module> modules = getFilteredModules(neon, panel.category);
        String tooltip = null;

        int contentHeight = computeContentHeight(modules);
        int bodyHeight = panel.collapsed ? 0 : Math.min(MAX_PANEL_BODY_HEIGHT, Math.max(ROW_HEIGHT, contentHeight));
        int totalHeight = HEADER_HEIGHT + bodyHeight;

        // Unified Liquid Glass backdrop for the panel
        RenderUtils.drawLiquidGlass(ctx, panel.x, panel.y, PANEL_WIDTH, totalHeight, accent);
        // Header accent strip
        ctx.fill(panel.x + 1, panel.y + 1, panel.x + PANEL_WIDTH - 1, panel.y + 3, accent);
        ctx.drawTextWithShadow(this.textRenderer, panel.category.getDisplayName(), panel.x + 7, panel.y + 6, COLOR_TEXT);
        String indicator = panel.collapsed ? "+" : "-";
        ctx.drawTextWithShadow(this.textRenderer, indicator, panel.x + PANEL_WIDTH - 11, panel.y + 6, COLOR_TEXT_DIM);

        if (panel.collapsed) {
            return null;
        }

        int maxScroll = Math.max(0, contentHeight - bodyHeight);
        panel.scrollOffset = Math.max(0, Math.min(maxScroll, panel.scrollOffset));

        int bodyY = panel.y + HEADER_HEIGHT;
        ctx.drawHorizontalLine(panel.x + 2, panel.x + PANEL_WIDTH - 3, bodyY, 0x38FFFFFF);

        if (modules.isEmpty()) {
            ctx.drawTextWithShadow(this.textRenderer, "No matches", panel.x + 7, bodyY + 4, COLOR_TEXT_DIM);
            return null;
        }

        ctx.enableScissor(panel.x + 1, bodyY + 1, panel.x + PANEL_WIDTH - 1, bodyY + bodyHeight - 1);
        int curY = bodyY - panel.scrollOffset;

        for (Module mod : modules) {
            boolean hovered = RenderUtils.isHovered(mouseX, mouseY, panel.x, curY, PANEL_WIDTH, ROW_HEIGHT)
                    && RenderUtils.isHovered(mouseX, mouseY, panel.x, bodyY, PANEL_WIDTH, bodyHeight);

            if (mod.isEnabled()) {
                int enabledTint = (accent & 0x00FFFFFF) | 0x38000000;
                ctx.fill(panel.x + 2, curY + 1, panel.x + PANEL_WIDTH - 2, curY + ROW_HEIGHT - 1, enabledTint);
                ctx.fill(panel.x + 2, curY + 1, panel.x + 4, curY + ROW_HEIGHT - 1, accent);
            } else if (hovered) {
                ctx.fill(panel.x + 2, curY + 1, panel.x + PANEL_WIDTH - 2, curY + ROW_HEIGHT - 1, 0x26FFFFFF);
            }

            ctx.drawTextWithShadow(this.textRenderer, mod.getName(), panel.x + 7, curY + 4, COLOR_TEXT);

            // Clear ON / OFF pill indicator
            String stateText = mod.isEnabled() ? "ON" : "OFF";
            int pillW = mod.isEnabled() ? 18 : 22;
            int pillX = panel.x + PANEL_WIDTH - pillW - 14;
            int pillBg = mod.isEnabled() ? accent : 0x55202634;
            ctx.fill(pillX, curY + 3, pillX + pillW, curY + ROW_HEIGHT - 3, pillBg);
            ctx.drawTextWithShadow(this.textRenderer, stateText, pillX + 3, curY + 4, mod.isEnabled() ? 0xFFFFFFFF : COLOR_TEXT_DIM);

            boolean expanded = EXPANDED_MODULES.contains(mod.getName());
            ctx.drawTextWithShadow(this.textRenderer, expanded ? "v" : ">", panel.x + PANEL_WIDTH - 10, curY + 4, COLOR_TEXT_DIM);

            if (hovered) {
                tooltip = mod.getDescription();
            }
            curY += ROW_HEIGHT;

            if (expanded) {
                String bindTip = renderKeybindRow(ctx, mod, panel.x, curY, bodyY, bodyHeight, mouseX, mouseY);
                if (bindTip != null) {
                    tooltip = bindTip;
                }
                curY += ROW_HEIGHT;

                for (Setting<?> setting : mod.getSettings()) {
                    if (!setting.isVisible()) {
                        continue;
                    }
                    String sTip = renderSettingRow(ctx, setting, panel.x, curY, bodyY, bodyHeight, accent, mouseX, mouseY);
                    if (sTip != null) {
                        tooltip = sTip;
                    }
                    curY += ROW_HEIGHT;
                }
            }
        }

        ctx.disableScissor();
        return tooltip;
    }

    private String renderKeybindRow(DrawContext ctx, Module mod, int x, int y, int bodyY, int bodyH, int mouseX, int mouseY) {
        boolean hovered = RenderUtils.isHovered(mouseX, mouseY, x, y, PANEL_WIDTH, ROW_HEIGHT)
                && RenderUtils.isHovered(mouseX, mouseY, x, bodyY, PANEL_WIDTH, bodyH);
        ctx.fill(x + 3, y, x + PANEL_WIDTH - 3, y + ROW_HEIGHT, hovered ? 0x33FFFFFF : COLOR_SETTING_BG);

        String label;
        if (listeningBindModule == mod) {
            label = "Bind: [...]";
        } else {
            KeybindSetting.Keybind kb = mod.getKeybind();
            String modeTag = kb.mode() == KeybindSetting.BindMode.HOLD ? " (H)" : "";
            label = "Bind: " + KeyNameUtils.formatBind(kb) + modeTag;
        }
        ctx.drawTextWithShadow(this.textRenderer, label, x + 9, y + 4, COLOR_TEXT_DIM);
        return hovered ? "Left-click to bind (ESC clears) | Right-click to toggle Hold/Toggle" : null;
    }

    private String renderSettingRow(DrawContext ctx, Setting<?> setting, int x, int y, int bodyY, int bodyH, int accent, int mouseX, int mouseY) {
        boolean hovered = RenderUtils.isHovered(mouseX, mouseY, x, y, PANEL_WIDTH, ROW_HEIGHT)
                && RenderUtils.isHovered(mouseX, mouseY, x, bodyY, PANEL_WIDTH, bodyH);
        ctx.fill(x + 3, y, x + PANEL_WIDTH - 3, y + ROW_HEIGHT, hovered ? 0x33FFFFFF : COLOR_SETTING_BG);

        if (setting instanceof BooleanSetting boolSetting) {
            ctx.drawTextWithShadow(this.textRenderer, boolSetting.getName(), x + 9, y + 4, COLOR_TEXT);
            int boxX = x + PANEL_WIDTH - 15;
            int boxY = y + 3;
            RenderUtils.drawBox(ctx, boxX, boxY, 9, 9, boolSetting.get() ? accent : 0x6618202C, COLOR_BORDER);
        } else if (setting instanceof NumberSetting numSetting) {
            double pct = (numSetting.getMax() > numSetting.getMin())
                    ? (numSetting.get() - numSetting.getMin()) / (numSetting.getMax() - numSetting.getMin())
                    : 0.0;
            int fillW = (int) Math.round((PANEL_WIDTH - 6) * pct);
            ctx.fill(x + 3, y + ROW_HEIGHT - 3, x + 3 + fillW, y + ROW_HEIGHT - 1, accent);
            String val = String.format(Locale.ROOT, "%.2f", numSetting.get()).replaceAll("\\.?0+$", "");
            ctx.drawTextWithShadow(this.textRenderer, numSetting.getName(), x + 9, y + 3, COLOR_TEXT);
            int valW = this.textRenderer.getWidth(val);
            ctx.drawTextWithShadow(this.textRenderer, val, x + PANEL_WIDTH - valW - 7, y + 3, COLOR_TEXT_DIM);
        } else if (setting instanceof EnumSetting<?> enumSetting) {
            ctx.drawTextWithShadow(this.textRenderer, enumSetting.getName(), x + 9, y + 4, COLOR_TEXT);
            String val = enumSetting.get().name();
            int valW = this.textRenderer.getWidth(val);
            ctx.drawTextWithShadow(this.textRenderer, val, x + PANEL_WIDTH - valW - 7, y + 4, accent);
        } else if (setting instanceof ColorSetting colorSetting) {
            ctx.drawTextWithShadow(this.textRenderer, colorSetting.getName(), x + 9, y + 4, COLOR_TEXT);
            int swatchX = x + PANEL_WIDTH - 17;
            int swatchY = y + 3;
            RenderUtils.drawBox(ctx, swatchX, swatchY, 11, 9, colorSetting.get(), COLOR_BORDER);
        } else if (setting instanceof BlockListSetting listSetting) {
            String text = listSetting.getName() + " (" + listSetting.get().size() + ")";
            ctx.drawTextWithShadow(this.textRenderer, text, x + 9, y + 4, COLOR_TEXT_DIM);
        }

        return hovered ? setting.getDescription() : null;
    }

    private void renderTooltip(DrawContext ctx, String text, int accent, int mouseX, int mouseY) {
        int pad = 6;
        int w = this.textRenderer.getWidth(text) + pad * 2;
        int h = 16;
        int tx = Math.min(mouseX + 10, this.width - w - 4);
        int ty = Math.min(mouseY + 12, this.height - h - 4);
        RenderUtils.drawLiquidGlass(ctx, tx, ty, w, h, accent);
        ctx.drawTextWithShadow(this.textRenderer, text, tx + pad, ty + 4, COLOR_TEXT);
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

        // Top search bar
        int searchW = 190;
        int searchX = (this.width - searchW) / 2;
        if (RenderUtils.isHovered(mx, my, searchX, 8, searchW, 22)) {
            searchFocused = true;
            return true;
        }
        searchFocused = false;

        NeonClient neon = NeonClient.getInstance();
        if (neon == null) {
            return super.mouseClicked(click, doubled);
        }

        // HUD Editor button
        int hudBtnW = 72;
        int hudBtnX = this.width - hudBtnW - 12;
        if (button == 0 && RenderUtils.isHovered(mx, my, hudBtnX, 8, hudBtnW, 22)) {
            if (this.client != null) {
                this.client.setScreen(new HudEditorScreen(this));
            }
            return true;
        }

        // Disable All button
        int offBtnW = 68;
        int offBtnX = hudBtnX - offBtnW - 6;
        if (button == 0 && RenderUtils.isHovered(mx, my, offBtnX, 8, offBtnW, 22)) {
            neon.getModuleManager().disableAll();
            saveSoon();
            return true;
        }

        for (Category cat : Category.values()) {
            PanelState panel = PANEL_STATES.get(cat);
            if (panel == null) {
                continue;
            }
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

            if (panel.collapsed) {
                continue;
            }

            List<Module> modules = getFilteredModules(neon, panel.category);
            int contentHeight = computeContentHeight(modules);
            int bodyHeight = Math.min(MAX_PANEL_BODY_HEIGHT, Math.max(ROW_HEIGHT, contentHeight));
            int bodyY = panel.y + HEADER_HEIGHT;

            if (!RenderUtils.isHovered(mx, my, panel.x, bodyY, PANEL_WIDTH, bodyHeight)) {
                continue;
            }

            int curY = bodyY - panel.scrollOffset;
            for (Module mod : modules) {
                if (RenderUtils.isHovered(mx, my, panel.x, curY, PANEL_WIDTH, ROW_HEIGHT)) {
                    if (button == 0) {
                        mod.toggle();
                        saveSoon();
                    } else if (button == 1) {
                        if (!EXPANDED_MODULES.remove(mod.getName())) {
                            EXPANDED_MODULES.add(mod.getName());
                        }
                    }
                    return true;
                }
                curY += ROW_HEIGHT;

                if (EXPANDED_MODULES.contains(mod.getName())) {
                    if (RenderUtils.isHovered(mx, my, panel.x, curY, PANEL_WIDTH, ROW_HEIGHT)) {
                        if (button == 0) {
                            listeningBindModule = mod;
                        } else if (button == 1) {
                            KeybindSetting.Keybind kb = mod.getKeybind();
                            KeybindSetting.BindMode nextMode = kb.mode() == KeybindSetting.BindMode.TOGGLE
                                    ? KeybindSetting.BindMode.HOLD
                                    : KeybindSetting.BindMode.TOGGLE;
                            mod.setKeybind(new KeybindSetting.Keybind(kb.code(), kb.inputType(), nextMode));
                            saveSoon();
                        }
                        return true;
                    }
                    curY += ROW_HEIGHT;

                    for (Setting<?> setting : mod.getSettings()) {
                        if (!setting.isVisible()) {
                            continue;
                        }
                        if (RenderUtils.isHovered(mx, my, panel.x, curY, PANEL_WIDTH, ROW_HEIGHT)) {
                            handleSettingClick(setting, panel.x + 3, PANEL_WIDTH - 6, mx, button);
                            return true;
                        }
                        curY += ROW_HEIGHT;
                    }
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    private void handleSettingClick(Setting<?> setting, int x, int width, double mouseX, int button) {
        if (button != 0) {
            return;
        }
        if (setting instanceof BooleanSetting boolSetting) {
            boolSetting.toggle();
            saveSoon();
        } else if (setting instanceof NumberSetting numSetting) {
            draggingSlider = numSetting;
            sliderX = x;
            sliderWidth = width;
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
        if (draggingSlider == null || sliderWidth <= 0) {
            return;
        }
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
            draggingPanel.y = (int) Math.max(36, Math.min(this.height - HEADER_HEIGHT - 4, click.y() - dragOffsetY));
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
        for (PanelState panel : PANEL_STATES.values()) {
            if (panel.collapsed) {
                continue;
            }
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
            if (!searchQuery.isEmpty()) {
                searchQuery = "";
                return true;
            }
            close();
            return true;
        }

        if (key == GLFW.GLFW_KEY_BACKSPACE && !searchQuery.isEmpty()) {
            searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
            return true;
        }

        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (listeningBindModule != null) {
            return true;
        }
        if (input.isValidChar()) {
            searchFocused = true;
            searchQuery += input.asString();
            return true;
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
        if (searchQuery.isBlank()) {
            return all;
        }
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

    private int computeContentHeight(List<Module> modules) {
        int h = 0;
        for (Module mod : modules) {
            h += ROW_HEIGHT;
            if (EXPANDED_MODULES.contains(mod.getName())) {
                h += ROW_HEIGHT;
                for (Setting<?> setting : mod.getSettings()) {
                    if (setting.isVisible()) {
                        h += ROW_HEIGHT;
                    }
                }
            }
        }
        return h;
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
