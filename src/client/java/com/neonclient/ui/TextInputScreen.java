package com.neonclient.ui;

import com.neonclient.setting.StringSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Small popup for editing a text setting: title, CANCEL / DONE, an input box with a clear button.
 * Enter = done, Esc = cancel, Ctrl+V pastes, Ctrl+A / Delete clears.
 */
public class TextInputScreen extends Screen {
    private static final int ACCENT = 0xFF3B9BFF;
    private static final int TEXT = 0xFFF2F5FA;
    private static final int MUTED = 0xFF8A94A6;

    private final Screen parent;
    private final StringSetting setting;
    private final Runnable onSave;
    private String value;

    private int px, py, pw, ph, bx, by, bw, bh;

    public TextInputScreen(Screen parent, StringSetting setting, Runnable onSave) {
        super(Text.literal(setting.getName()));
        this.parent = parent;
        this.setting = setting;
        this.onSave = onSave;
        this.value = setting.get();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private void layout() {
        pw = Math.min(520, width - 40);
        ph = setting.getDescription() == null || setting.getDescription().isEmpty() ? 100 : 118;
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        bx = px + 20;
        by = py + 40;
        bw = pw - 40;
        bh = 28;
    }

    private String niceTitle() {
        String n = setting.getName();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (i > 0 && Character.isUpperCase(c) && Character.isLowerCase(n.charAt(i - 1))) sb.append(' ');
            sb.append(c);
        }
        return sb.toString().toUpperCase(java.util.Locale.ROOT);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        layout();
        ctx.fill(0, 0, width, height, 0x99060A10);
        RenderUtils.fillRoundedRect(ctx, px, py, pw, ph, 10, 0xF0141922);
        RenderUtils.drawBorder(ctx, px, py, pw, ph, 0x33FFFFFF);

        ctx.drawTextWithShadow(textRenderer, "CANCEL", px + 20, py + 14, ACCENT);
        String title = niceTitle();
        ctx.drawTextWithShadow(textRenderer, title, px + pw / 2 - textRenderer.getWidth(title) / 2, py + 14, TEXT);
        String done = "DONE";
        ctx.drawTextWithShadow(textRenderer, done, px + pw - 20 - textRenderer.getWidth(done), py + 14, ACCENT);

        RenderUtils.fillRoundedRect(ctx, bx, by, bw, bh, 8, 0xFF1F2632);
        boolean caret = System.currentTimeMillis() / 500 % 2 == 0;
        int maxW = bw - 44;
        String shown = value;
        while (shown.length() > 1 && textRenderer.getWidth(shown) > maxW) {
            shown = shown.substring(1); // keep the end visible
        }
        int ty = by + (bh - 8) / 2;
        if (value.isEmpty()) {
            ctx.drawTextWithShadow(textRenderer, "Type here...", bx + 14, ty, MUTED);
        } else {
            ctx.drawTextWithShadow(textRenderer, shown, bx + 14, ty, TEXT);
        }
        if (caret) {
            int cx = bx + 14 + (value.isEmpty() ? 0 : textRenderer.getWidth(shown)) + 1;
            ctx.fill(cx, by + 7, cx + 1, by + bh - 7, TEXT);
        }
        if (!value.isEmpty()) {
            int cx = bx + bw - 18;
            int cy = by + bh / 2;
            boolean hot = clearHit(mouseX, mouseY);
            RenderUtils.fillRoundedRect(ctx, cx - 7, cy - 7, 14, 14, 7, hot ? 0xFF6B7280 : 0xFF4B5563);
            ctx.drawTextWithShadow(textRenderer, "x", cx - textRenderer.getWidth("x") / 2, cy - 4, 0xFF141922);
        }
        String desc = setting.getDescription();
        if (desc != null && !desc.isEmpty()) {
            String d = desc;
            while (d.length() > 4 && textRenderer.getWidth(d) > pw - 40) d = d.substring(0, d.length() - 4) + "...";
            ctx.drawTextWithShadow(textRenderer, d, px + 20, by + bh + 10, MUTED);
        }
    }

    private boolean clearHit(double mx, double my) {
        int cx = bx + bw - 18;
        int cy = by + bh / 2;
        return !value.isEmpty() && mx >= cx - 8 && mx <= cx + 8 && my >= cy - 8 && my <= cy + 8;
    }

    private void commit() {
        setting.set(value);
        if (onSave != null) onSave.run();
        close();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() != 0) return true;
        double mx = click.x();
        double my = click.y();
        if (my >= py + 8 && my <= py + 28) {
            if (mx >= px + 14 && mx <= px + 20 + textRenderer.getWidth("CANCEL") + 6) {
                close();
                return true;
            }
            if (mx >= px + pw - 26 - textRenderer.getWidth("DONE") && mx <= px + pw - 14) {
                commit();
                return true;
            }
        }
        if (clearHit(mx, my)) {
            value = "";
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        boolean ctrl = (input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
        } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            commit();
        } else if (ctrl && key == GLFW.GLFW_KEY_V) {
            String clip = client != null ? client.keyboard.getClipboard() : "";
            if (clip != null) {
                String joined = value + clip.replace("\r", "").replace("\n", "");
                value = joined.length() > setting.getMaxLength() ? joined.substring(0, setting.getMaxLength()) : joined;
            }
        } else if (ctrl && (key == GLFW.GLFW_KEY_A || key == GLFW.GLFW_KEY_BACKSPACE) || key == GLFW.GLFW_KEY_DELETE) {
            value = "";
        } else if (key == GLFW.GLFW_KEY_BACKSPACE && !value.isEmpty()) {
            value = value.substring(0, value.length() - 1);
        }
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (input.isValidChar() && value.length() < setting.getMaxLength()) {
            value += input.asString();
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
