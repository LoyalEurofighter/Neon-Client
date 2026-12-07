package com.neonclient.ui.clickgui;

import com.neonclient.NeonClient;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Clean 2D {@link DrawContext} ClickGUI with live search bar, draggable category panels,
 * scissor-clipped scrolling, setting widgets, tooltips, and HUD Editor shortcut.
 */
public class ClickGuiScreen extends Screen {
    private static final int PANEL_WIDTH = 122;
    private static final int HEADER_HEIGHT = 16;
    private static final int ROW_HEIGHT = 15;
    private static final int MAX_PANEL_BODY_HEIGHT = 240;

    private static final int COLOR_BG = 0xE6111622;
    private static final int COLOR_HEADER = 0xF0182234;
    private static final int COLOR_ROW_HOVER = 0xFF1F2C42;
    private static final int COLOR_ROW_ENABLED = 0xFF163547;
    private static final int COLOR_SETTING_BG = 0xEE0D121B;
    private static final int COLOR_BORDER = 0xFF283A52;
    private static final int COLOR_ACCENT = 0xFF00E5FF;
    private static final int COLOR_TEXT = 0xFFF2F6FA;
    private static final int COLOR_TEXT_DIM = 0xFF9FB0C4;

    private static final int[] COLOR_PRESETS = {
            0xFF00E5FF, 0xFF00FF88, 0xFFFF4444, 0xFFFFAA00, 0xFFBB66FF, 0xFFFFFFFF
    };

    private static final Map<Category, PanelState> PANEL_STATES = new EnumMap<>(Category.class);
    private static final Set<String> EXPANDED_MODULES = new HashSet<>();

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
        super(Text.literal("Neon ClickGUI"));
    }

    @Override
    protected void init() {
        super.init();
        if (PANEL_STATES.isEmpty()) {
            int startX = 14;
            int y = 36;
            int x = startX;
            for (Category cat : Category.values()) {
                if (x + PANEL_WIDTH > this.width - 10 && x > startX) {
                    x = startX;
                    y += 140;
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

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0x66060910);

        NeonClient neon = NeonClient.getInstance();
        if (neon == null) {
            return;
        }

        renderTopBar(ctx, mouseX, mouseY);

        String hoveredTooltip = null;
        for (Category cat : Category.values()) {
            PanelState panel = PANEL_STATES.get(cat);
            if (panel == null) {
                continue;
            }
            String tip = renderPanel(ctx, neon, panel, mouseX, mouseY);
            if (tip != null) {
                hoveredTooltip = tip;
            }
        }

        if (hoveredTooltip != null && !hoveredTooltip.isBlank()) {
            renderTooltip(ctx, hoveredTooltip, mouseX, mouseY);
        }
    }

    private void renderTopBar(DrawContext ctx, int mouseX, int mouseY) {
        int searchW = 190;
        int searchH = 18;
        int searchX = (this.width - searchW) / 2;
        int searchY = 10;

        int borderColor = searchFocused ? COLOR_ACCENT : COLOR_BORDER;
        RenderUtils.drawBox(ctx, searchX, searchY, searchW, searchH, COLOR_BG, borderColor);

        String display = searchQuery.isEmpty()
                ? (searchFocused ? "_" : "Search modules...")
                : searchQuery + (searchFocused ? "_" : "");
        int textColor = searchQuery.isEmpty() && !searchFocused ? COLOR_TEXT_DIM : COLOR_TEXT;
        ctx.drawTextWithShadow(this.textRenderer, display, searchX + 6, searchY + 5, textColor);

        // HUD Editor shortcut button
        int btnW = 74;
        int btnH = 18;
        int btnX = this.width - btnW - 12;
        int btnY = 10;
        boolean btnHover = RenderUtils.isHovered(mouseX, mouseY, btnX, btnY, btnW, btnH);
        RenderUtils.drawBox(ctx, btnX, btnY, btnW, btnH, btnHover ? COLOR_ROW_HOVER : COLOR_HEADER, btnHover ? COLOR_ACCENT : COLOR_BORDER);
        ctx.drawTextWithShadow(this.textRenderer, "HUD Editor", btnX + 9, btnY + 5, COLOR_TEXT);
    }

    private String renderPanel(DrawContext ctx, NeonClient neon, PanelState panel, int mouseX, int mouseY) {
        List<Module> modules = getFilteredModules(neon, panel.category);
        String tooltip = null;

        // Header
        RenderUtils.drawBox(ctx, panel.x, panel.y, PANEL_WIDTH, HEADER_HEIGHT, COLOR_HEADER, COLOR_BORDER);
        ctx.fill(panel.x, panel.y, panel.x + PANEL_WIDTH, panel.y + 2, COLOR_ACCENT);
        ctx.drawTextWithShadow(this.textRenderer, panel.category.getDisplayName(), panel.x + 6, panel.y + 4, COLOR_TEXT);
        String indicator = panel.collapsed ? "+" : "-";
        ctx.drawTextWithShadow(this.textRenderer, indicator, panel.x + PANEL_WIDTH - 10, panel.y + 4, COLOR_TEXT_DIM);

        if (panel.collapsed) {
            return null;
        }

        int contentHeight = computeContentHeight(modules);
        int bodyHeight = Math.min(MAX_PANEL_BODY_HEIGHT, Math.max(ROW_HEIGHT, contentHeight));
        int maxScroll = Math.max(0, contentHeight - bodyHeight);
        panel.scrollOffset = Math.max(0, Math.min(maxScroll, panel.scrollOffset));

        int bodyY = panel.y + HEADER_HEIGHT;
        RenderUtils.drawBox(ctx, panel.x, bodyY, PANEL_WIDTH, bodyHeight, COLOR_BG, COLOR_BORDER);

        if (modules.isEmpty()) {
            ctx.drawTextWithShadow(this.textRenderer, "No matches", panel.x + 6, bodyY + 4, COLOR_TEXT_DIM);
            return null;
        }

        ctx.enableScissor(panel.x + 1, bodyY + 1, panel.x + PANEL_WIDTH - 1, bodyY + bodyHeight - 1);
        int curY = bodyY - panel.scrollOffset;

        for (Module mod : modules) {
            boolean hovered = RenderUtils.isHovered(mouseX, mouseY, panel.x, curY, PANEL_WIDTH, ROW_HEIGHT)
                    && RenderUtils.isHovered(mouseX, mouseY, panel.x, bodyY, PANEL_WIDTH, bodyHeight);

            int rowBg = mod.isEnabled() ? COLOR_ROW_ENABLED : (hovered ? COLOR_ROW_HOVER : COLOR_BG);
            ctx.fill(panel.x + 1, curY, panel.x + PANEL_WIDTH - 1, curY + ROW_HEIGHT, rowBg);
            if (mod.isEnabled()) {
                ctx.fill(panel.x + 1, curY, panel.x + 3, curY + ROW_HEIGHT, COLOR_ACCENT);
            }

            ctx.drawTextWithShadow(this.textRenderer, mod.getName(), panel.x + 6, curY + 4, mod.isEnabled() ? COLOR_ACCENT : COLOR_TEXT);

            boolean expanded = EXPANDED_MODULES.contains(mod.getName());
            String suffix = expanded ? "v" : ">";
            ctx.drawTextWithShadow(this.textRenderer, suffix, panel.x + PANEL_WIDTH - 10, curY + 4, COLOR_TEXT_DIM);

            if (hovered) {
                tooltip = mod.getDescription();
            }
            curY += ROW_HEIGHT;

            if (expanded) {
                // Built-in Keybind row
                String bindTip = renderKeybindRow(ctx, mod, panel.x, curY, bodyY, bodyHeight, mouseX, mouseY);
                if (bindTip != null) {
                    tooltip = bindTip;
                }
                curY += ROW_HEIGHT;

                for (Setting<?> setting : mod.getSettings()) {
                    if (!setting.isVisible()) {
                        continue;
                    }
                    String sTip = renderSettingRow(ctx, setting, panel.x, curY, bodyY, bodyHeight, mouseX, mouseY);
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
        ctx.fill(x + 2, y, x + PANEL_WIDTH - 2, y + ROW_HEIGHT, hovered ? COLOR_ROW_HOVER : COLOR_SETTING_BG);

        String label;
        if (listeningBindModule == mod) {
            label = "Bind: [...]";
        } else {
            KeybindSetting.Keybind kb = mod.getKeybind();
            String modeTag = kb.mode() == KeybindSetting.BindMode.HOLD ? " (H)" : "";
            label = "Bind: " + KeyNameUtils.formatBind(kb) + modeTag;
        }
        ctx.drawTextWithShadow(this.textRenderer, label, x + 8, y + 4, COLOR_TEXT_DIM);
        return hovered ? "Left-click to bind (ESC clears) | Right-click to toggle Hold/Toggle" : null;
    }

    private String renderSettingRow(DrawContext ctx, Setting<?> setting, int x, int y, int bodyY, int bodyH, int mouseX, int mouseY) {
        boolean hovered = RenderUtils.isHovered(mouseX, mouseY, x, y, PANEL_WIDTH, ROW_HEIGHT)
                && RenderUtils.isHovered(mouseX, mouseY, x, bodyY, PANEL_WIDTH, bodyH);
        ctx.fill(x + 2, y, x + PANEL_WIDTH - 2, y + ROW_HEIGHT, hovered ? COLOR_ROW_HOVER : COLOR_SETTING_BG);

        if (setting instanceof BooleanSetting boolSetting) {
            ctx.drawTextWithShadow(this.textRenderer, boolSetting.getName(), x + 8, y + 4, COLOR_TEXT);
            int boxX = x + PANEL_WIDTH - 14;
            int boxY = y + 3;
            RenderUtils.drawBox(ctx, boxX, boxY, 9, 9, boolSetting.get() ? COLOR_ACCENT : 0xFF1A2230, COLOR_BORDER);
        } else if (setting instanceof NumberSetting numSetting) {
            double pct = (numSetting.getMax() > numSetting.getMin())
                    ? (numSetting.get() - numSetting.getMin()) / (numSetting.getMax() - numSetting.getMin())
                    : 0.0;
            int fillW = (int) Math.round((PANEL_WIDTH - 4) * pct);
            ctx.fill(x + 2, y + ROW_HEIGHT - 3, x + 2 + fillW, y + ROW_HEIGHT - 1, COLOR_ACCENT);
            String val = String.format(Locale.ROOT, "%.2f", numSetting.get()).replaceAll("\\.?0+$", "");
            ctx.drawTextWithShadow(this.textRenderer, numSetting.getName(), x + 8, y + 3, COLOR_TEXT);
            int valW = this.textRenderer.getWidth(val);
            ctx.drawTextWithShadow(this.textRenderer, val, x + PANEL_WIDTH - valW - 6, y + 3, COLOR_TEXT_DIM);
        } else if (setting instanceof EnumSetting<?> enumSetting) {
            ctx.drawTextWithShadow(this.textRenderer, enumSetting.getName(), x + 8, y + 4, COLOR_TEXT);
            String val = enumSetting.get().name();
            int valW = this.textRenderer.getWidth(val);
            ctx.drawTextWithShadow(this.textRenderer, val, x + PANEL_WIDTH - valW - 6, y + 4, COLOR_ACCENT);
        } else if (setting instanceof ColorSetting colorSetting) {
            ctx.drawTextWithShadow(this.textRenderer, colorSetting.getName(), x + 8, y + 4, COLOR_TEXT);
            int swatchX = x + PANEL_WIDTH - 16;
            int swatchY = y + 3;
            RenderUtils.drawBox(ctx, swatchX, swatchY, 11, 9, colorSetting.get(), COLOR_BORDER);
        } else if (setting instanceof BlockListSetting listSetting) {
            String text = listSetting.getName() + " (" + listSetting.get().size() + ")";
            ctx.drawTextWithShadow(this.textRenderer, text, x + 8, y + 4, COLOR_TEXT_DIM);
        }

        return hovered ? setting.getDescription() : null;
    }

    private void renderTooltip(DrawContext ctx, String text, int mouseX, int mouseY) {
        int pad = 5;
        int w = this.textRenderer.getWidth(text) + pad * 2;
        int h = 15;
        int tx = Math.min(mouseX + 10, this.width - w - 4);
        int ty = Math.min(mouseY + 12, this.height - h - 4);
        RenderUtils.drawBox(ctx, tx, ty, w, h, 0xF20C1018, COLOR_ACCENT);
        ctx.drawTextWithShadow(this.textRenderer, text, tx + pad, ty + 4, COLOR_TEXT);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        int button = click.button();

        // If listening for a bind, capture mouse button (except primary click which cancels if outside)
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
        if (RenderUtils.isHovered(mx, my, searchX, 10, searchW, 18)) {
            searchFocused = true;
            return true;
        }
        searchFocused = false;

        // HUD Editor button
        int btnW = 74;
        int btnX = this.width - btnW - 12;
        if (button == 0 && RenderUtils.isHovered(mx, my, btnX, 10, btnW, 18)) {
            if (this.client != null) {
                this.client.setScreen(new HudEditorScreen(this));
            }
            return true;
        }

        NeonClient neon = NeonClient.getInstance();
        if (neon == null) {
            return super.mouseClicked(click, doubled);
        }

        for (Category cat : Category.values()) {
            PanelState panel = PANEL_STATES.get(cat);
            if (panel == null) {
                continue;
            }
            // Header click: drag or collapse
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
                    // Keybind row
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
                            handleSettingClick(setting, panel.x + 2, PANEL_WIDTH - 4, mx, button);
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
            draggingPanel.y = (int) Math.max(32, Math.min(this.height - HEADER_HEIGHT - 4, click.y() - dragOffsetY));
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

        // Pressing the ClickGUI bind key (default Right Shift) closes the GUI
        NeonClient neon = NeonClient.getInstance();
        if (neon != null) {
            ClickGuiModule guiMod = neon.getModuleManager().get(ClickGuiModule.class);
            if (guiMod != null && guiMod.getKeybind().isBound()
                    && guiMod.getKeybind().inputType() == KeybindSetting.InputType.KEYBOARD
                    && guiMod.getKeybind().code() == key) {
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
        super.close();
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
                h += ROW_HEIGHT; // Keybind row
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
