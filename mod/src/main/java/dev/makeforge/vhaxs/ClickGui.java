package dev.makeforge.vhaxs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.*;

/** Crimson/graphite ClickGUI with searchable modules, category navigation and live settings. */
public class ClickGui extends Screen {
    private static final int W = 620, H = 390, ROW = 22;
    private static final int BG = 0xF00C0D12, PANEL = 0xFF171922, PANEL_HOVER = 0xFF222632,
        ACCENT = 0xFFFF3155, ACCENT_DIM = 0xFF4A1725, TEXT = 0xFFF2F3F7,
        SUBTEXT = 0xFF9298A8, SIDEBAR = 0xFF101117, SIDEBAR_SEL = 0xFF28131B;
    private record Clickable(int x, int y, int w, int h, Runnable action) {
        boolean hit(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }
    private final List<Clickable> leftClicks = new ArrayList<>(), rightClicks = new ArrayList<>();
    private String search = ""; private Category cat = null; private int scroll = 0; private String expanded = null;

    public ClickGui() { super(Text.literal("V-HAXS")); }
    @Override public boolean shouldPause() { return false; }
    private int x0() { return (width - W) / 2; }
    private int y0() { return (height - H) / 2; }
    private List<Module> visible() {
        return ModuleManager.ALL.stream()
            .filter(m -> cat == null || m.category == cat)
            .filter(m -> search.isEmpty() || m.name.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))
                || m.description.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT)))
            .toList();
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        leftClicks.clear(); rightClicks.clear();
        super.render(c, mx, my, delta);
        int x = x0(), y = y0(), right = x + W;
        var tr = textRenderer;
        c.fill(x - 2, y - 2, right + 2, y + H + 2, 0xFF343744);
        c.fill(x, y, right, y + H, BG);
        c.fill(x, y, right, y + 3, ACCENT);
        c.fill(x, y + 3, x + 150, y + H, SIDEBAR);
        c.fill(x + 150, y + 3, x + 151, y + H, 0xFF292C37);

        c.drawText(tr, "V-HAXS", x + 16, y + 15, ACCENT, false);
        c.drawText(tr, "CLIENT CONTROL CENTER", x + 16, y + 31, SUBTEXT, false);
        int enabled = (int) ModuleManager.ALL.stream().filter(Module::isEnabled).count();
        c.fill(x + 14, y + 54, x + 136, y + 91, PANEL);
        c.drawText(tr, "ACTIVE MODULES", x + 23, y + 62, SUBTEXT, false);
        c.drawText(tr, enabled + " / " + ModuleManager.ALL.size(), x + 23, y + 76, TEXT, false);

        String[] names = new String[Category.values().length + 1];
        names[0] = "Overview";
        for (Category k : Category.values()) names[k.ordinal() + 1] = k.label;
        int catY = y + 106;
        for (int i = 0; i < names.length; i++) {
            boolean selected = (i == 0 && cat == null) || (cat != null && i == cat.ordinal() + 1);
            int ry = catY + i * 25, idx = i;
            c.fill(x + 8, ry, x + 142, ry + 22, selected ? SIDEBAR_SEL : SIDEBAR);
            if (selected) c.fill(x + 8, ry, x + 11, ry + 22, ACCENT);
            c.drawText(tr, names[i], x + 19, ry + 7, selected ? TEXT : SUBTEXT, false);
            leftClicks.add(new Clickable(x + 8, ry, 134, 22, () -> { cat = idx == 0 ? null : Category.values()[idx - 1]; scroll = 0; expanded = null; }));
        }

        int sx = x + 166, sw = W - 184;
        c.drawText(tr, cat == null ? "MODULE LIBRARY" : cat.label.toUpperCase(Locale.ROOT), sx, y + 15, TEXT, false);
        c.drawText(tr, "Right-click a module for settings", sx, y + 31, SUBTEXT, false);
        c.fill(sx, y + 48, sx + sw, y + 72, PANEL);
        c.drawText(tr, search.isEmpty() ? "Search modules and descriptions..." : search + "_",
            sx + 9, y + 56, search.isEmpty() ? SUBTEXT : TEXT, false);
        c.drawText(tr, "RIGHT SHIFT  /  CLOSE", right - 145, y + 16, SUBTEXT, false);

        List<Module> list = visible();
        c.drawText(tr, list.size() + " RESULTS", sx, y + 82, SUBTEXT, false);
        int listTop = y + 101, listBottom = y + H - 24, rowY = listTop - scroll * ROW;
        for (Module mo : list) {
            int settingHeight = mo.name.equals(expanded) && !mo.settings.isEmpty() ? mo.settings.size() * ROW : 0;
            int rowH = ROW + settingHeight;
            if (rowY + rowH > listTop && rowY < listBottom) {
                boolean hovered = mx >= sx && mx < right - 18 && my >= rowY && my < rowY + ROW - 2;
                c.fill(sx, rowY, right - 18, rowY + ROW - 2, mo.isEnabled() ? ACCENT_DIM : hovered ? PANEL_HOVER : PANEL);
                if (mo.isEnabled()) c.fill(sx, rowY, sx + 3, rowY + ROW - 2, ACCENT);
                c.drawText(tr, mo.name, sx + 10, rowY + 7, mo.isEnabled() ? TEXT : 0xFFD5D7DF, false);
                String tag = mo.localOnly ? "LOCAL" : mo.category.label.toUpperCase(Locale.ROOT);
                int tagW = tr.getWidth(tag);
                c.drawText(tr, tag, right - 34 - tagW - (mo.settings.isEmpty() ? 0 : 18), rowY + 7, SUBTEXT, false);
                if (!mo.settings.isEmpty()) c.drawText(tr, mo.name.equals(expanded) ? "−" : "+", right - 31, rowY + 6, ACCENT, false);
                final Module target = mo;
                leftClicks.add(new Clickable(sx, rowY, right - 18 - sx, ROW - 2, () -> target.toggle(MinecraftClient.getInstance())));
                if (!mo.settings.isEmpty()) rightClicks.add(new Clickable(sx, rowY, right - 18 - sx, ROW - 2,
                    () -> expanded = target.name.equals(expanded) ? null : target.name));
                if (mo.name.equals(expanded)) {
                    int sy = rowY + ROW;
                    for (Module.Setting st : mo.settings) {
                        c.fill(sx + 4, sy, right - 22, sy + ROW - 2, 0xFF12141A);
                        c.drawText(tr, st.display(), sx + 12, sy + 7, TEXT, false);
                        c.fill(right - 72, sy + 3, right - 53, sy + ROW - 5, PANEL_HOVER);
                        c.fill(right - 47, sy + 3, right - 28, sy + ROW - 5, PANEL_HOVER);
                        c.drawText(tr, "−", right - 66, sy + 7, TEXT, false);
                        c.drawText(tr, "+", right - 41, sy + 7, TEXT, false);
                        final Module.Setting setting = st;
                        leftClicks.add(new Clickable(right - 72, sy + 3, 19, ROW - 7, () -> setting.adjust(-setting.step)));
                        leftClicks.add(new Clickable(right - 47, sy + 3, 19, ROW - 7, () -> setting.adjust(setting.step)));
                        sy += ROW;
                    }
                }
            }
            rowY += rowH;
        }
        c.drawText(tr, "V-HAXS  •  Fabric 1.21.11", sx, y + H - 15, SUBTEXT, false);
    }

    @Override public boolean mouseClicked(Click click, boolean doubled) {
        List<Clickable> targets = click.button() == 0 ? leftClicks : click.button() == 1 ? rightClicks : null;
        if (targets != null) for (Clickable target : targets) if (target.hit(click.x(), click.y())) {
            target.action.run(); return true;
        }
        return super.mouseClicked(click, doubled);
    }
    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        scroll = Math.max(0, scroll - (int) Math.signum(vertical)); return true;
    }
    @Override public boolean charTyped(CharInput input) {
        search += new String(Character.toChars(input.codepoint())); scroll = 0; return true;
    }
    @Override public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
            search = search.substring(0, search.length() - 1); return true;
        }
        return super.keyPressed(input);
    }
}
