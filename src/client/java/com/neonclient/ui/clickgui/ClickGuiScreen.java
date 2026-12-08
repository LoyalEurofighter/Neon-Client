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
import java.util.List;
import java.util.Locale;

/**
 * Krypton-inspired obsidian ({@code #0A0E14}) & crimson-accent ClickGUI dashboard:
 * <ul>
 *   <li>Left category sidebar with module counts ({@code All Modules} + each category)</li>
 *   <li>Live search bar and scrollable multi-column module card grid</li>
 *   <li>Dedicated centered Module Settings modal on right-click</li>
 *   <li>Built-in {@code HUD Editor}, {@code Profiles}, {@code Friends}, and {@code Disable All} controls</li>
 * </ul>
 */
public class ClickGuiScreen extends Screen {
    private enum Page {
        MODULES,
        PROFILES,
        FRIENDS
    }

    // Krypton #0A0E14 obsidian + glowing red palette
    private static final int BG_SURFACE = 0xF20A0E14;
    private static final int BG_SIDEBAR = 0xFF0D121A;
    private static final int BG_CARD = 0xFF101722;
    private static final int BG_CARD_HOVER = 0xFF162030;
    private static final int BG_INPUT = 0xFF080B10;
    private static final int BORDER_DEFAULT = 0xFF1E293B;
    private static final int DEFAULT_ACCENT = 0xFFFF3344;
    private static final int TEXT_PRIMARY = 0xFFF1F5F9;
    private static final int TEXT_MUTED = 0xFF94A3B8;
    private static final int STATUS_GREEN = 0xFF22C55E;

    private static final int[] COLOR_PRESETS = {
            0xFFFF3344, 0xFFEF4444, 0xFF00E5FF, 0xFF22C55E, 0xFFF59E0B, 0xFFA855F7
    };

    private final Screen parent;
    private final long openedAtNanos = System.nanoTime();

    private Page activePage = Page.MODULES;
    private Category selectedCategory = null; // null = All Modules
    private Module editingModule = null;

    private String searchQuery = "";
    private boolean searchFocused = false;
    private String inputBuffer = "";
    private boolean inputFocused = false;
    private int scrollOffset = 0;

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
    public boolean shouldPause() {
        return false;
    }

    private int getAccent(NeonClient neon) {
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        return hud != null ? hud.accentColor.get() : DEFAULT_ACCENT;
    }

    private int[] getFrame() {
        int fw = Math.min(540, this.width - 24);
        int fh = Math.min(320, this.height - 24);
        int fx = (this.width - fw) / 2;
        int fy = (this.height - fh) / 2;
        return new int[]{fx, fy, fw, fh};
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0x8804060A);

        NeonClient neon = NeonClient.getInstance();
        if (neon == null) return;
        int accent = getAccent(neon);

        int[] f = getFrame();
        int fx = f[0], fy = f[1], fw = f[2], fh = f[3];

        // Main Krypton obsidian container
        RenderUtils.drawBox(ctx, fx, fy, fw, fh, BG_SURFACE, BORDER_DEFAULT);
        ctx.fill(fx + 1, fy + 1, fx + fw - 1, fy + 3, accent);

        renderHeader(ctx, neon, fx, fy, fw, accent, mouseX, mouseY);
        renderSidebar(ctx, neon, fx, fy + 28, 112, fh - 28, accent, mouseX, mouseY);

        int contentX = fx + 112;
        int contentY = fy + 28;
        int contentW = fw - 112;
        int contentH = fh - 28;

        if (activePage == Page.MODULES) {
            renderModulesGrid(ctx, neon, contentX, contentY, contentW, contentH, accent, mouseX, mouseY);
        } else if (activePage == Page.PROFILES) {
            renderProfilesPane(ctx, neon, contentX, contentY, contentW, contentH, accent, mouseX, mouseY);
        } else if (activePage == Page.FRIENDS) {
            renderFriendsPane(ctx, neon, contentX, contentY, contentW, contentH, accent, mouseX, mouseY);
        }

        if (editingModule != null) {
            renderModuleSettingsModal(ctx, editingModule, accent, mouseX, mouseY);
        }
    }

    private void renderHeader(DrawContext ctx, NeonClient neon, int fx, int fy, int fw, int accent, int mouseX, int mouseY) {
        ctx.fill(fx + 1, fy + 3, fx + fw - 1, fy + 28, BG_SIDEBAR);
        ctx.drawHorizontalLine(fx + 1, fx + fw - 2, fy + 28, BORDER_DEFAULT);

        RenderUtils.drawLogo(ctx, fx + 8, fy + 7, 16);
        ctx.drawTextWithShadow(this.textRenderer, "Neon-Client", fx + 28, fy + 11, TEXT_PRIMARY);

        int enabledCount = neon.getModuleManager().getEnabledModules().size();
        int totalCount = neon.getModuleManager().getAll().size();
        String badge = enabledCount + "/" + totalCount + " Active";
        int bw = this.textRenderer.getWidth(badge) + 10;
        int bx = fx + 100;
        int badgeTint = (accent & 0x00FFFFFF) | 0x26000000;
        RenderUtils.drawBox(ctx, bx, fy + 8, bw, 14, badgeTint, (accent & 0x00FFFFFF) | 0x66000000);
        ctx.drawTextWithShadow(this.textRenderer, badge, bx + 5, fy + 11, TEXT_PRIMARY);

        // Right-aligned header action buttons
        int btnY = fy + 7;
        int btnH = 16;
        int curRight = fx + fw - 8;

        curRight = drawHeaderButton(ctx, "Disable All", curRight, btnY, btnH, false, accent, mouseX, mouseY) - 5;
        curRight = drawHeaderButton(ctx, "HUD", curRight, btnY, btnH, false, accent, mouseX, mouseY) - 5;
        curRight = drawHeaderButton(ctx, "Friends", curRight, btnY, btnH, activePage == Page.FRIENDS, accent, mouseX, mouseY) - 5;
        drawHeaderButton(ctx, "Profiles", curRight, btnY, btnH, activePage == Page.PROFILES, accent, mouseX, mouseY);
    }

    private int drawHeaderButton(DrawContext ctx, String label, int rightEdge, int y, int h, boolean active, int accent, int mouseX, int mouseY) {
        int w = this.textRenderer.getWidth(label) + 12;
        int x = rightEdge - w;
        boolean hover = editingModule == null && RenderUtils.isHovered(mouseX, mouseY, x, y, w, h);
        int bg = active ? ((accent & 0x00FFFFFF) | 0x40000000) : (hover ? BG_CARD_HOVER : BG_CARD);
        int border = (active || hover) ? accent : BORDER_DEFAULT;
        RenderUtils.drawBox(ctx, x, y, w, h, bg, border);
        ctx.drawTextWithShadow(this.textRenderer, label, x + 6, y + 4, TEXT_PRIMARY);
        return x;
    }

    private void renderSidebar(DrawContext ctx, NeonClient neon, int x, int y, int w, int h, int accent, int mouseX, int mouseY) {
        ctx.fill(x + 1, y, x + w, y + h - 1, BG_SIDEBAR);
        ctx.drawVerticalLine(x + w, y, y + h - 1, BORDER_DEFAULT);

        int curY = y + 8;
        // "All Modules" item
        renderSidebarItem(ctx, "All Modules", neon.getModuleManager().getAll().size(),
                activePage == Page.MODULES && selectedCategory == null,
                x + 6, curY, w - 12, 18, accent, mouseX, mouseY);
        curY += 22;

        for (Category cat : Category.values()) {
            int count = neon.getModuleManager().getByCategory(cat).size();
            boolean active = activePage == Page.MODULES && selectedCategory == cat;
            renderSidebarItem(ctx, cat.getDisplayName(), count, active, x + 6, curY, w - 12, 18, accent, mouseX, mouseY);
            curY += 21;
        }
    }

    private void renderSidebarItem(DrawContext ctx, String label, int count, boolean selected, int x, int y, int w, int h, int accent, int mouseX, int mouseY) {
        boolean hover = editingModule == null && RenderUtils.isHovered(mouseX, mouseY, x, y, w, h);
        int bg = selected ? ((accent & 0x00FFFFFF) | 0x2C000000) : (hover ? BG_CARD_HOVER : BG_SIDEBAR);
        int border = selected ? ((accent & 0x00FFFFFF) | 0x77000000) : (hover ? BORDER_DEFAULT : BG_SIDEBAR);
        RenderUtils.drawBox(ctx, x, y, w, h, bg, border);
        if (selected) {
            ctx.fill(x, y + 2, x + 2, y + h - 2, accent);
        }
        ctx.drawTextWithShadow(this.textRenderer, label, x + 7, y + 5, selected ? TEXT_PRIMARY : TEXT_MUTED);
        String cStr = String.valueOf(count);
        int cw = this.textRenderer.getWidth(cStr);
        ctx.drawTextWithShadow(this.textRenderer, cStr, x + w - cw - 6, y + 5, selected ? accent : TEXT_MUTED);
    }

    private void renderModulesGrid(DrawContext ctx, NeonClient neon, int x, int y, int w, int h, int accent, int mouseX, int mouseY) {
        // Search bar
        int pad = 10;
        int searchY = y + 8;
        int searchW = w - pad * 2;
        RenderUtils.drawBox(ctx, x + pad, searchY, searchW, 18, BG_INPUT, searchFocused ? accent : BORDER_DEFAULT);
        String sText = searchQuery.isEmpty()
                ? (searchFocused ? "_" : "Search modules... (Right-click any card for settings)")
                : searchQuery + (searchFocused ? "_" : "");
        ctx.drawTextWithShadow(this.textRenderer, sText, x + pad + 6, searchY + 5,
                searchQuery.isEmpty() && !searchFocused ? TEXT_MUTED : TEXT_PRIMARY);

        List<Module> modules = getFilteredModules(neon);
        int gridX = x + pad;
        int gridY = searchY + 24;
        int gridW = searchW;
        int gridH = h - 38;

        int cols = gridW >= 360 ? 3 : 2;
        int gap = 6;
        int cardW = (gridW - gap * (cols - 1)) / cols;
        int cardH = 38;

        int rows = (int) Math.ceil(modules.size() / (double) cols);
        int contentH = rows * (cardH + gap);
        int maxScroll = Math.max(0, contentH - gridH);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset));

        ctx.enableScissor(gridX, gridY, gridX + gridW, gridY + gridH);
        for (int i = 0; i < modules.size(); i++) {
            Module mod = modules.get(i);
            int col = i % cols;
            int row = i / cols;
            int cx = gridX + col * (cardW + gap);
            int cy = gridY + row * (cardH + gap) - scrollOffset;

            if (cy + cardH < gridY || cy > gridY + gridH) continue;

            boolean hover = editingModule == null
                    && RenderUtils.isHovered(mouseX, mouseY, cx, cy, cardW, cardH)
                    && RenderUtils.isHovered(mouseX, mouseY, gridX, gridY, gridW, gridH);

            int bg = mod.isEnabled()
                    ? ((accent & 0x00FFFFFF) | 0x22000000)
                    : (hover ? BG_CARD_HOVER : BG_CARD);
            int border = mod.isEnabled()
                    ? ((accent & 0x00FFFFFF) | 0x88000000)
                    : (hover ? 0xFF334155 : BORDER_DEFAULT);

            RenderUtils.drawBox(ctx, cx, cy, cardW, cardH, bg, border);
            if (mod.isEnabled()) {
                ctx.fill(cx + 1, cy + 1, cx + 3, cy + cardH - 1, accent);
            }

            // Status dot + Module name
            int dotColor = mod.isEnabled() ? STATUS_GREEN : 0xFF475569;
            ctx.fill(cx + 7, cy + 8, cx + 11, cy + 12, dotColor);
            ctx.drawTextWithShadow(this.textRenderer, mod.getName(), cx + 15, cy + 6, TEXT_PRIMARY);

            // Keybind badge or settings dots on top-right
            String rightTag = mod.getKeybind().isBound() ? KeyNameUtils.formatBind(mod.getKeybind()) : "...";
            int rw = this.textRenderer.getWidth(rightTag);
            ctx.drawTextWithShadow(this.textRenderer, rightTag, cx + cardW - rw - 6, cy + 6,
                    mod.getKeybind().isBound() ? accent : TEXT_MUTED);

            // Truncated description line
            String desc = truncate(mod.getDescription(), cardW - 14);
            ctx.drawTextWithShadow(this.textRenderer, desc, cx + 7, cy + 22, TEXT_MUTED);
        }
        ctx.disableScissor();
    }

    private void renderProfilesPane(DrawContext ctx, NeonClient neon, int x, int y, int w, int h, int accent, int mouseX, int mouseY) {
        int pad = 12;
        ctx.drawTextWithShadow(this.textRenderer, "Profiles  (Active: " + neon.getConfigManager().getActiveProfile() + ")", x + pad, y + 10, TEXT_PRIMARY);

        int inY = y + 26;
        RenderUtils.drawBox(ctx, x + pad, inY, w - pad * 2 - 64, 18, BG_INPUT, inputFocused ? accent : BORDER_DEFAULT);
        String txt = inputBuffer.isEmpty() ? (inputFocused ? "_" : "New profile name...") : inputBuffer + (inputFocused ? "_" : "");
        ctx.drawTextWithShadow(this.textRenderer, txt, x + pad + 6, inY + 5, inputBuffer.isEmpty() && !inputFocused ? TEXT_MUTED : TEXT_PRIMARY);

        int saveX = x + w - pad - 58;
        boolean saveHover = RenderUtils.isHovered(mouseX, mouseY, saveX, inY, 58, 18);
        RenderUtils.drawBox(ctx, saveX, inY, 58, 18, saveHover ? accent : BG_CARD, accent);
        ctx.drawTextWithShadow(this.textRenderer, "Save", saveX + 16, inY + 5, TEXT_PRIMARY);

        int curY = inY + 26;
        for (String name : neon.getConfigManager().listProfiles()) {
            if (curY + 20 > y + h - 8) break;
            boolean active = name.equals(neon.getConfigManager().getActiveProfile());
            boolean hover = RenderUtils.isHovered(mouseX, mouseY, x + pad, curY, w - pad * 2, 18);
            RenderUtils.drawBox(ctx, x + pad, curY, w - pad * 2, 18, hover ? BG_CARD_HOVER : BG_CARD, active ? accent : BORDER_DEFAULT);
            ctx.drawTextWithShadow(this.textRenderer, name, x + pad + 8, curY + 5, active ? TEXT_PRIMARY : TEXT_MUTED);
            ctx.drawTextWithShadow(this.textRenderer, active ? "Active" : "Load", x + w - pad - 40, curY + 5, active ? STATUS_GREEN : accent);
            curY += 22;
        }
    }

    private void renderFriendsPane(DrawContext ctx, NeonClient neon, int x, int y, int w, int h, int accent, int mouseX, int mouseY) {
        int pad = 12;
        ctx.drawTextWithShadow(this.textRenderer, "Friends  (" + neon.getFriendManager().getFriends().size() + ")", x + pad, y + 10, TEXT_PRIMARY);

        int inY = y + 26;
        RenderUtils.drawBox(ctx, x + pad, inY, w - pad * 2 - 64, 18, BG_INPUT, inputFocused ? accent : BORDER_DEFAULT);
        String txt = inputBuffer.isEmpty() ? (inputFocused ? "_" : "Player username...") : inputBuffer + (inputFocused ? "_" : "");
        ctx.drawTextWithShadow(this.textRenderer, txt, x + pad + 6, inY + 5, inputBuffer.isEmpty() && !inputFocused ? TEXT_MUTED : TEXT_PRIMARY);

        int addX = x + w - pad - 58;
        boolean addHover = RenderUtils.isHovered(mouseX, mouseY, addX, inY, 58, 18);
        RenderUtils.drawBox(ctx, addX, inY, 58, 18, addHover ? accent : BG_CARD, accent);
        ctx.drawTextWithShadow(this.textRenderer, "Add", addX + 19, inY + 5, TEXT_PRIMARY);

        int curY = inY + 26;
        for (String friend : neon.getFriendManager().getFriends()) {
            if (curY + 20 > y + h - 8) break;
            boolean hover = RenderUtils.isHovered(mouseX, mouseY, x + pad, curY, w - pad * 2, 18);
            RenderUtils.drawBox(ctx, x + pad, curY, w - pad * 2, 18, hover ? BG_CARD_HOVER : BG_CARD, BORDER_DEFAULT);
            ctx.drawTextWithShadow(this.textRenderer, friend, x + pad + 8, curY + 5, STATUS_GREEN);
            ctx.drawTextWithShadow(this.textRenderer, "Remove", x + w - pad - 48, curY + 5, accent);
            curY += 22;
        }
    }

    private void renderModuleSettingsModal(DrawContext ctx, Module mod, int accent, int mouseX, int mouseY) {
        ctx.fill(0, 0, this.width, this.height, 0x99020408);

        List<Setting<?>> visibleSettings = new ArrayList<>();
        for (Setting<?> s : mod.getSettings()) {
            if (s.isVisible()) visibleSettings.add(s);
        }

        int modalW = 280;
        int rowH = 18;
        int modalH = Math.min(24 + 18 + (visibleSettings.size() + 3) * rowH + 28, this.height - 24);
        int mx = (this.width - modalW) / 2;
        int my = (this.height - modalH) / 2;

        RenderUtils.drawBox(ctx, mx, my, modalW, modalH, BG_SURFACE, accent);
        ctx.fill(mx, my, mx + modalW, my + 20, accent);
        ctx.drawTextWithShadow(this.textRenderer, mod.getName() + " — Settings", mx + 8, my + 6, 0xFFFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, "X", mx + modalW - 12, my + 6, 0xFFFFFFFF);

        int curY = my + 25;
        ctx.drawTextWithShadow(this.textRenderer, truncate(mod.getDescription(), modalW - 16), mx + 8, curY, TEXT_MUTED);
        curY += 14;
        ctx.drawHorizontalLine(mx + 6, mx + modalW - 7, curY, BORDER_DEFAULT);
        curY += 4;

        for (Setting<?> setting : visibleSettings) {
            renderModalSettingRow(ctx, setting, mx + 8, curY, modalW - 16, rowH, accent, mouseX, mouseY);
            curY += rowH;
        }

        // Keybind row
        boolean bindHover = RenderUtils.isHovered(mouseX, mouseY, mx + 8, curY, modalW - 16, rowH);
        ctx.fill(mx + 8, curY, mx + modalW - 8, curY + rowH - 1, bindHover ? BG_CARD_HOVER : BG_CARD);
        String bindVal = listeningBindModule == mod
                ? "[Press Key...]"
                : KeyNameUtils.formatBind(mod.getKeybind()) + " (" + mod.getKeybind().mode().name() + ")";
        ctx.drawTextWithShadow(this.textRenderer, "Keybind", mx + 12, curY + 5, TEXT_PRIMARY);
        int bw = this.textRenderer.getWidth(bindVal);
        ctx.drawTextWithShadow(this.textRenderer, bindVal, mx + modalW - 12 - bw, curY + 5, accent);
        curY += rowH;

        renderModalToggleRow(ctx, "Enabled", mod.isEnabled(), mx + 8, curY, modalW - 16, rowH, accent, mouseX, mouseY);
        curY += rowH;
        renderModalToggleRow(ctx, "Visible in ArrayList", mod.isDrawn(), mx + 8, curY, modalW - 16, rowH, accent, mouseX, mouseY);

        int btnY = my + modalH - 22;
        int btnW = 64;
        boolean resetHover = RenderUtils.isHovered(mouseX, mouseY, mx + 8, btnY, btnW, 16);
        RenderUtils.drawBox(ctx, mx + 8, btnY, btnW, 16, resetHover ? BG_CARD_HOVER : BG_CARD, BORDER_DEFAULT);
        ctx.drawTextWithShadow(this.textRenderer, "Reset", mx + 24, btnY + 4, TEXT_PRIMARY);

        boolean backHover = RenderUtils.isHovered(mouseX, mouseY, mx + modalW - btnW - 8, btnY, btnW, 16);
        RenderUtils.drawBox(ctx, mx + modalW - btnW - 8, btnY, btnW, 16, backHover ? accent : BG_CARD, BORDER_DEFAULT);
        ctx.drawTextWithShadow(this.textRenderer, "Done", mx + modalW - btnW + 12, btnY + 4, TEXT_PRIMARY);
    }

    private void renderModalToggleRow(DrawContext ctx, String label, boolean state, int x, int y, int w, int h, int accent, int mouseX, int mouseY) {
        boolean hover = RenderUtils.isHovered(mouseX, mouseY, x, y, w, h);
        ctx.fill(x, y, x + w, y + h - 1, hover ? BG_CARD_HOVER : BG_CARD);
        ctx.drawTextWithShadow(this.textRenderer, label, x + 4, y + 5, TEXT_PRIMARY);
        RenderUtils.drawBox(ctx, x + w - 14, y + 4, 10, 10, state ? accent : BG_INPUT, BORDER_DEFAULT);
    }

    private void renderModalSettingRow(DrawContext ctx, Setting<?> setting, int x, int y, int w, int h, int accent, int mouseX, int mouseY) {
        boolean hover = RenderUtils.isHovered(mouseX, mouseY, x, y, w, h);
        ctx.fill(x, y, x + w, y + h - 1, hover ? BG_CARD_HOVER : BG_CARD);

        if (setting instanceof BooleanSetting boolSetting) {
            ctx.drawTextWithShadow(this.textRenderer, boolSetting.getName(), x + 4, y + 5, TEXT_PRIMARY);
            RenderUtils.drawBox(ctx, x + w - 14, y + 4, 10, 10, boolSetting.get() ? accent : BG_INPUT, BORDER_DEFAULT);
        } else if (setting instanceof NumberSetting numSetting) {
            double pct = (numSetting.getMax() > numSetting.getMin())
                    ? (numSetting.get() - numSetting.getMin()) / (numSetting.getMax() - numSetting.getMin())
                    : 0.0;
            int barX = x + 100;
            int barW = w - 142;
            int barY = y + 7;
            ctx.fill(barX, barY, barX + barW, barY + 4, BG_INPUT);
            ctx.fill(barX, barY, barX + (int) Math.round(barW * pct), barY + 4, accent);
            ctx.drawTextWithShadow(this.textRenderer, numSetting.getName(), x + 4, y + 5, TEXT_PRIMARY);
            String val = String.format(Locale.ROOT, "%.2f", numSetting.get()).replaceAll("\\.?0+$", "");
            int vw = this.textRenderer.getWidth(val);
            ctx.drawTextWithShadow(this.textRenderer, val, x + w - vw - 4, y + 5, TEXT_MUTED);
        } else if (setting instanceof EnumSetting<?> enumSetting) {
            ctx.drawTextWithShadow(this.textRenderer, enumSetting.getName(), x + 4, y + 5, TEXT_PRIMARY);
            String val = enumSetting.get().name();
            int vw = this.textRenderer.getWidth(val);
            ctx.drawTextWithShadow(this.textRenderer, val, x + w - vw - 4, y + 5, accent);
        } else if (setting instanceof ColorSetting colorSetting) {
            ctx.drawTextWithShadow(this.textRenderer, colorSetting.getName(), x + 4, y + 5, TEXT_PRIMARY);
            RenderUtils.drawBox(ctx, x + w - 18, y + 4, 14, 10, colorSetting.get(), BORDER_DEFAULT);
        } else if (setting instanceof BlockListSetting listSetting) {
            ctx.drawTextWithShadow(this.textRenderer, listSetting.getName() + " (" + listSetting.get().size() + " blocks)", x + 4, y + 5, TEXT_MUTED);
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

        NeonClient neon = NeonClient.getInstance();
        if (neon == null) return super.mouseClicked(click, doubled);

        if (editingModule != null) {
            return handleModalClick(editingModule, mx, my, button);
        }

        int[] f = getFrame();
        int fx = f[0], fy = f[1], fw = f[2], fh = f[3];

        // Header buttons
        if (button == 0 && RenderUtils.isHovered(mx, my, fx, fy, fw, 28)) {
            int curRight = fx + fw - 8;
            int wDisable = this.textRenderer.getWidth("Disable All") + 12;
            if (RenderUtils.isHovered(mx, my, curRight - wDisable, fy + 7, wDisable, 16)) {
                neon.getModuleManager().disableAll();
                saveSoon();
                return true;
            }
            curRight -= wDisable + 5;

            int wHud = this.textRenderer.getWidth("HUD") + 12;
            if (RenderUtils.isHovered(mx, my, curRight - wHud, fy + 7, wHud, 16)) {
                if (this.client != null) this.client.setScreen(new HudEditorScreen(this));
                return true;
            }
            curRight -= wHud + 5;

            int wFriends = this.textRenderer.getWidth("Friends") + 12;
            if (RenderUtils.isHovered(mx, my, curRight - wFriends, fy + 7, wFriends, 16)) {
                activePage = Page.FRIENDS;
                inputBuffer = "";
                inputFocused = false;
                return true;
            }
            curRight -= wFriends + 5;

            int wProfiles = this.textRenderer.getWidth("Profiles") + 12;
            if (RenderUtils.isHovered(mx, my, curRight - wProfiles, fy + 7, wProfiles, 16)) {
                activePage = Page.PROFILES;
                inputBuffer = "";
                inputFocused = false;
                return true;
            }
        }

        // Sidebar clicks
        if (button == 0 && RenderUtils.isHovered(mx, my, fx, fy + 28, 112, fh - 28)) {
            int curY = fy + 36;
            if (RenderUtils.isHovered(mx, my, fx + 6, curY, 100, 18)) {
                activePage = Page.MODULES;
                selectedCategory = null;
                scrollOffset = 0;
                return true;
            }
            curY += 22;
            for (Category cat : Category.values()) {
                if (RenderUtils.isHovered(mx, my, fx + 6, curY, 100, 18)) {
                    activePage = Page.MODULES;
                    selectedCategory = cat;
                    scrollOffset = 0;
                    return true;
                }
                curY += 21;
            }
        }

        int contentX = fx + 112;
        int contentY = fy + 28;
        int contentW = fw - 112;
        int contentH = fh - 28;

        if (activePage == Page.PROFILES) {
            return handleProfilesClick(neon, contentX, contentY, contentW, mx, my, button);
        }
        if (activePage == Page.FRIENDS) {
            return handleFriendsClick(neon, contentX, contentY, contentW, mx, my, button);
        }

        // Search bar click
        int pad = 10;
        int searchY = contentY + 8;
        int searchW = contentW - pad * 2;
        if (RenderUtils.isHovered(mx, my, contentX + pad, searchY, searchW, 18)) {
            searchFocused = true;
            return true;
        }
        searchFocused = false;

        // Module cards click
        List<Module> modules = getFilteredModules(neon);
        int gridX = contentX + pad;
        int gridY = searchY + 24;
        int gridW = searchW;
        int gridH = contentH - 38;
        if (!RenderUtils.isHovered(mx, my, gridX, gridY, gridW, gridH)) {
            return super.mouseClicked(click, doubled);
        }

        int cols = gridW >= 360 ? 3 : 2;
        int gap = 6;
        int cardW = (gridW - gap * (cols - 1)) / cols;
        int cardH = 38;

        for (int i = 0; i < modules.size(); i++) {
            Module mod = modules.get(i);
            int cx = gridX + (i % cols) * (cardW + gap);
            int cy = gridY + (i / cols) * (cardH + gap) - scrollOffset;
            if (RenderUtils.isHovered(mx, my, cx, cy, cardW, cardH)) {
                if (button == 0) {
                    mod.toggle();
                    saveSoon();
                } else if (button == 1) {
                    editingModule = mod;
                }
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    private boolean handleModalClick(Module mod, double mx, double my, int button) {
        List<Setting<?>> visibleSettings = new ArrayList<>();
        for (Setting<?> s : mod.getSettings()) {
            if (s.isVisible()) visibleSettings.add(s);
        }

        int modalW = 280;
        int rowH = 18;
        int modalH = Math.min(24 + 18 + (visibleSettings.size() + 3) * rowH + 28, this.height - 24);
        int x = (this.width - modalW) / 2;
        int y = (this.height - modalH) / 2;

        if (!RenderUtils.isHovered(mx, my, x, y, modalW, modalH)) {
            editingModule = null;
            return true;
        }
        if (button == 0 && RenderUtils.isHovered(mx, my, x + modalW - 18, y, 18, 20)) {
            editingModule = null;
            return true;
        }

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

        int curY = y + 43;
        for (Setting<?> setting : visibleSettings) {
            if (RenderUtils.isHovered(mx, my, x + 8, curY, modalW - 16, rowH)) {
                handleSettingClick(setting, x + 8 + 100, (modalW - 16) - 142, mx, button);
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

    private boolean handleProfilesClick(NeonClient neon, int x, int y, int w, double mx, double my, int button) {
        if (button != 0) return true;
        int pad = 12;
        int inY = y + 26;
        if (RenderUtils.isHovered(mx, my, x + pad, inY, w - pad * 2 - 64, 18)) {
            inputFocused = true;
            return true;
        }
        inputFocused = false;

        int saveX = x + w - pad - 58;
        if (RenderUtils.isHovered(mx, my, saveX, inY, 58, 18)) {
            String target = inputBuffer.isBlank() ? neon.getConfigManager().getActiveProfile() : inputBuffer.trim();
            neon.getConfigManager().saveProfile(target);
            inputBuffer = "";
            return true;
        }

        int curY = inY + 26;
        for (String name : neon.getConfigManager().listProfiles()) {
            if (RenderUtils.isHovered(mx, my, x + pad, curY, w - pad * 2, 18)) {
                neon.getConfigManager().loadProfile(name);
                return true;
            }
            curY += 22;
        }
        return true;
    }

    private boolean handleFriendsClick(NeonClient neon, int x, int y, int w, double mx, double my, int button) {
        if (button != 0) return true;
        int pad = 12;
        int inY = y + 26;
        if (RenderUtils.isHovered(mx, my, x + pad, inY, w - pad * 2 - 64, 18)) {
            inputFocused = true;
            return true;
        }
        inputFocused = false;

        int addX = x + w - pad - 58;
        if (RenderUtils.isHovered(mx, my, addX, inY, 58, 18) && !inputBuffer.isBlank()) {
            neon.getFriendManager().add(inputBuffer.trim());
            inputBuffer = "";
            saveSoon();
            return true;
        }

        int curY = inY + 26;
        for (String friend : new ArrayList<>(neon.getFriendManager().getFriends())) {
            if (RenderUtils.isHovered(mx, my, x + pad, curY, w - pad * 2, 18)) {
                neon.getFriendManager().remove(friend);
                saveSoon();
                return true;
            }
            curY += 22;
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
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (draggingSlider != null) {
            draggingSlider = null;
            saveSoon();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (editingModule == null && activePage == Page.MODULES) {
            scrollOffset -= (int) Math.round(verticalAmount * 20.0);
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
            if ((activePage == Page.PROFILES || activePage == Page.FRIENDS) && !inputBuffer.isEmpty()) {
                inputBuffer = inputBuffer.substring(0, inputBuffer.length() - 1);
                return true;
            }
            if (activePage == Page.MODULES && !searchQuery.isEmpty()) {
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
            if (activePage == Page.PROFILES || activePage == Page.FRIENDS) {
                inputFocused = true;
                inputBuffer += input.asString();
                return true;
            }
            if (activePage == Page.MODULES && editingModule == null) {
                searchFocused = true;
                searchQuery += input.asString();
                scrollOffset = 0;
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

    private List<Module> getFilteredModules(NeonClient neon) {
        List<Module> source = (selectedCategory == null)
                ? new ArrayList<>(neon.getModuleManager().getAll())
                : neon.getModuleManager().getByCategory(selectedCategory);
        if (searchQuery.isBlank()) return source;
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        List<Module> out = new ArrayList<>();
        for (Module mod : source) {
            if (mod.getName().toLowerCase(Locale.ROOT).contains(q)
                    || mod.getDescription().toLowerCase(Locale.ROOT).contains(q)) {
                out.add(mod);
            }
        }
        return out;
    }

    private String truncate(String text, int maxPixelWidth) {
        if (text == null || text.isEmpty() || this.textRenderer.getWidth(text) <= maxPixelWidth) {
            return text == null ? "" : text;
        }
        String ellipsis = "...";
        int limit = Math.max(0, maxPixelWidth - this.textRenderer.getWidth(ellipsis));
        String trimmed = this.textRenderer.trimToWidth(text, limit);
        return trimmed + ellipsis;
    }
}
