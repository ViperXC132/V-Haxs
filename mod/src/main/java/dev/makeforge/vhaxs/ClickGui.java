package dev.makeforge.vhaxs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.List;

/** Dark/crimson ClickGUI. Rendering uses DrawContext only (no raw GL). */
public class ClickGui extends Screen {
    private static final int W = 480, H = 300, ROW = 16, CRIM = 0xFFDC143C, BG = 0xE60D0D11, PANEL = 0xFF16161C;
    private String search = ""; private Category cat = null; private int scroll = 0;
    public ClickGui() { super(Text.literal("HAX")); }
    @Override public boolean shouldPause() { return false; }
    private int x0() { return (width - W) / 2; } private int y0() { return (height - H) / 2; }
    private List<Module> visible() {
        return ModuleManager.ALL.stream().filter(m -> cat == null || m.category == cat)
            .filter(m -> search.isEmpty() || m.name.toLowerCase().contains(search.toLowerCase())).toList(); }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        int x = x0(), y = y0(); var tr = textRenderer;
        c.fill(x, y, x + W, y + H, BG); c.fill(x, y, x + W, y + 2, CRIM);
        c.drawText(tr, "HAX", x + 8, y + 8, CRIM, true);
        c.fill(x + 60, y + 5, x + W - 8, y + 21, PANEL);
        c.drawText(tr, search.isEmpty() ? "Search modules..." : search + "_", x + 66, y + 9, search.isEmpty() ? 0xFF777788 : 0xFFFFFFFF, false);
        int cy = y + 30; String[] names = new String[Category.values().length + 1]; names[0] = "All";
        for (Category k : Category.values()) names[k.ordinal() + 1] = k.label;
        for (int i = 0; i < names.length; i++) { boolean sel = (i == 0 && cat == null) || (cat != null && i == cat.ordinal() + 1);
            c.fill(x + 6, cy + i * 20, x + 90, cy + i * 20 + 18, sel ? CRIM : PANEL); c.drawText(tr, names[i], x + 12, cy + i * 20 + 5, 0xFFFFFFFF, false); }
        List<Module> v = visible(); int max = Math.max(0, v.size() - (H - 40) / ROW); scroll = Math.min(scroll, max);
        for (int i = 0; i < (H - 40) / ROW && i + scroll < v.size(); i++) { Module m = v.get(i + scroll); int ry = y + 30 + i * ROW;
            boolean hov = mx >= x + 98 && mx < x + W - 6 && my >= ry && my < ry + ROW - 1;
            c.fill(x + 98, ry, x + W - 6, ry + ROW - 1, m.isEnabled() ? 0xFF8B0F26 : hov ? 0xFF22222C : PANEL);
            c.drawText(tr, m.name + (m.localOnly ? " *" : ""), x + 104, ry + 4, 0xFFFFFFFF, false);
            String d = tr.trimToWidth(m.description, 190); c.drawText(tr, d, x + W - 12 - tr.getWidth(d), ry + 4, 0xFF9A9AAA, false); }
        c.drawText(tr, "* local-world only   |   Right Shift / Esc closes", x + 98, y + H - 11, 0xFF777788, false);
    }
    @Override public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y(); int x = x0(), y = y0();
        if (click.button() != 0) return super.mouseClicked(click, doubled);
        for (int i = 0; i <= Category.values().length; i++) if (mx >= x + 6 && mx < x + 90 && my >= y + 30 + i * 20 && my < y + 48 + i * 20) { cat = i == 0 ? null : Category.values()[i - 1]; scroll = 0; return true; }
        List<Module> v = visible();
        for (int i = 0; i < (H - 40) / ROW && i + scroll < v.size(); i++) { int ry = y + 30 + i * ROW;
            if (mx >= x + 98 && mx < x + W - 6 && my >= ry && my < ry + ROW - 1) { v.get(i + scroll).toggle(MinecraftClient.getInstance()); return true; } }
        return super.mouseClicked(click, doubled);
    }
    @Override public boolean mouseScrolled(double mx, double my, double h, double v) { scroll = Math.max(0, scroll - (int) Math.signum(v)); return true; }
    @Override public boolean charTyped(CharInput in) { search += new String(Character.toChars(in.codepoint())); scroll = 0; return true; }
    @Override public boolean keyPressed(KeyInput in) {
        if (in.key() == GLFW.GLFW_KEY_RIGHT_SHIFT) { close(); return true; }
        if (in.key() == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) { search = search.substring(0, search.length() - 1); return true; }
        return super.keyPressed(in);
    }
}
