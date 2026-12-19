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

/** Dark/crimson ClickGUI. DrawContext rendering only (no raw GL).
 *  Click handling is region-based: every clickable rect is recorded during render() and consulted in mouseClicked(),
 *  so hit-boxes can never drift out of sync with what's actually drawn. */
public class ClickGui extends Screen {
    private static final int W = 520, H = 340, ROW = 17;
    private static final int BG = 0xF0101016, PANEL = 0xFF1B1B22, PANEL_HOVER = 0xFF24242E, ACCENT = 0xFFDC143C, ACCENT_DIM = 0xFF5A0A17,
        TEXT = 0xFFEAEAF0, SUBTEXT = 0xFF8A8A99, SIDEBAR = 0xFF0B0B0F, SIDEBAR_SEL = 0xFF1C0D11;

    private record Clickable(int x, int y, int w, int h, Runnable action) { boolean hit(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; } }
    private final List<Clickable> leftClicks = new ArrayList<>(), rightClicks = new ArrayList<>();
    private String search = ""; private Category cat = null; private int scroll = 0; private String expanded = null;

    public ClickGui() { super(Text.literal("HAX")); }
    @Override public boolean shouldPause() { return false; }
    private int x0() { return (width - W) / 2; } private int y0() { return (height - H) / 2; }
    private List<Module> visible() {
        return ModuleManager.ALL.stream().filter(mo -> cat == null || mo.category == cat)
            .filter(mo -> search.isEmpty() || mo.name.toLowerCase().contains(search.toLowerCase())).toList(); }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        leftClicks.clear(); rightClicks.clear();
        super.render(c, mx, my, delta);
        int x = x0(), y = y0(); var tr = textRenderer;
        c.fill(x - 1, y - 1, x + W + 1, y + H + 1, 0xFF2A2A34);
        c.fill(x, y, x + W, y + H, BG);
        c.fill(x, y, x + 96, y + H, SIDEBAR);
        c.fill(x, y, x + W, y + 2, ACCENT);

        c.drawText(tr, Text.literal("HAX").formatted(net.minecraft.util.Formatting.BOLD), x + 10, y + 8, ACCENT, false);
        c.drawText(tr, ModuleManager.ALL.size() + " modules", x + 10, y + 19, SUBTEXT, false);

        int sx = x + 110, sw = W - 120;
        c.fill(sx, y + 7, sx + sw, y + 22, PANEL);
        String ph = search.isEmpty() ? "Search..." : search;
        c.drawText(tr, ph + (search.isEmpty() ? "" : "_"), sx + 5, y + 11, search.isEmpty() ? SUBTEXT : TEXT, false);

        String[] names = new String[Category.values().length + 1]; names[0] = "All";
        for (Category k : Category.values()) names[k.ordinal() + 1] = k.label;
        int catY = y + 34;
        for (int i = 0; i < names.length; i++) {
            boolean sel = (i == 0 && cat == null) || (cat != null && i == cat.ordinal() + 1);
            int ry = catY + i * 20; int idx = i;
            c.fill(x + 1, ry, x + 95, ry + 19, sel ? SIDEBAR_SEL : SIDEBAR);
            if (sel) c.fill(x + 1, ry, x + 3, ry + 19, ACCENT);
            c.drawText(tr, names[i], x + 10, ry + 6, sel ? TEXT : SUBTEXT, false);
            leftClicks.add(new Clickable(x + 1, ry, 94, 19, () -> { cat = idx == 0 ? null : Category.values()[idx - 1]; scroll = 0; expanded = null; }));
        }

        List<Module> v = visible();
        int listTop = y + 32, listBottom = y + H - 14, rowY = listTop - scroll * ROW;
        for (Module mo : v) {
            int rowH = ROW + (mo.name.equals(expanded) && !mo.settings.isEmpty() ? mo.settings.size() * ROW + 4 : 0);
            if (rowY + rowH > listTop && rowY < listBottom) {
                boolean hov = mx >= sx && mx < x + W - 6 && my >= rowY && my < rowY + ROW - 1;
                c.fill(sx, rowY, x + W - 6, rowY + ROW - 1, mo.isEnabled() ? ACCENT_DIM : hov ? PANEL_HOVER : PANEL);
                if (mo.isEnabled()) c.fill(sx, rowY, sx + 2, rowY + ROW - 1, ACCENT);
                c.drawText(tr, mo.name + (mo.localOnly ? " \u00B7SP" : ""), sx + 8, rowY + 4, mo.isEnabled() ? TEXT : 0xFFCACAD4, false);
                if (!mo.settings.isEmpty()) c.drawText(tr, "\u2699", x + W - 20, rowY + 4, SUBTEXT, false);
                String d = tr.trimToWidth(mo.description, 170); c.drawText(tr, d, x + W - 32 - tr.getWidth(d), rowY + 4, SUBTEXT, false);
                final Module fm = mo;
                leftClicks.add(new Clickable(sx, rowY, x + W - 6 - sx, ROW - 1, () -> fm.toggle(MinecraftClient.getInstance())));
                if (!mo.settings.isEmpty()) rightClicks.add(new Clickable(sx, rowY, x + W - 6 - sx, ROW - 1, () -> expanded = fm.name.equals(expanded) ? null : fm.name));
                if (mo.name.equals(expanded)) {
                    int sy = rowY + ROW;
                    for (Module.Setting st : mo.settings) {
                        if (sy >= listTop && sy < listBottom) {
                            c.fill(sx + 6, sy, x + W - 6, sy + ROW - 2, 0xFF141419);
                            c.drawText(tr, st.display(), sx + 12, sy + 4, TEXT, false);
                            c.fill(x + W - 46, sy + 2, x + W - 34, sy + ROW - 4, PANEL); c.drawText(tr, "-", x + W - 43, sy + 4, TEXT, false);
                            c.fill(x + W - 28, sy + 2, x + W - 16, sy + ROW - 4, PANEL); c.drawText(tr, "+", x + W - 25, sy + 4, TEXT, false);
                            final Module.Setting fs = st;
                            leftClicks.add(new Clickable(x + W - 46, sy + 2, 12, ROW - 6, () -> fs.adjust(-fs.step)));
                            leftClicks.add(new Clickable(x + W - 28, sy + 2, 12, ROW - 6, () -> fs.adjust(fs.step)));
                        }
                        sy += ROW;
                    }
                }
            }
            rowY += rowH;
        }
        c.drawText(tr, "\u00B7SP = singleplayer only   |   Right-click = settings   |   R.Shift closes", sx, y + H - 11, SUBTEXT, false);
    }

    @Override public boolean mouseClicked(Click click, boolean doubled) {
        var list = click.button() == 0 ? leftClicks : click.button() == 1 ? rightClicks : null;
        if (list != null) for (var cl : list) if (cl.hit(click.x(), click.y())) { cl.action.run(); return true; }
        return super.mouseClicked(click, doubled);
    }
    @Override public boolean mouseScrolled(double mx, double my, double h, double v) { scroll = Math.max(0, scroll - (int) Math.signum(v)); return true; }
    @Override public boolean charTyped(CharInput in) { search += new String(Character.toChars(in.codepoint())); scroll = 0; return true; }
    @Override public boolean keyPressed(KeyInput in) {
        // Right Shift is handled exclusively in HaxClient's tick poll (both open and close) to avoid a double-fire flicker.
        if (in.key() == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) { search = search.substring(0, search.length() - 1); return true; }
        return super.keyPressed(in);
    }
}
