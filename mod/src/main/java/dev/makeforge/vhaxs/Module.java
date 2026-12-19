package dev.makeforge.vhaxs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

public class Module {
    /** One adjustable value on a module, shown as a -/+ row in the ClickGUI. */
    public static final class Setting {
        public final String name; public final double min, max, step; public final boolean isInt;
        private final DoubleSupplier get; private final DoubleConsumer set;
        public Setting(String name, double min, double max, double step, boolean isInt, DoubleSupplier get, DoubleConsumer set) {
            this.name = name; this.min = min; this.max = max; this.step = step; this.isInt = isInt; this.get = get; this.set = set;
        }
        public double get() { return get.getAsDouble(); }
        public void adjust(double d) { set.accept(Math.max(min, Math.min(max, round(get() + d)))); }
        private double round(double v) { return isInt ? Math.round(v) : Math.round(v * 100) / 100.0; }
        public String display() { return isInt ? name + ": " + (int) get() : name + ": " + String.format(java.util.Locale.ROOT, "%.2f", get()); }
    }

    public final String name, description; public final Category category;
    public final boolean localOnly, oneShot;
    public final List<Setting> settings = new ArrayList<>();
    private boolean enabled;
    private final Consumer<MinecraftClient> tick, onEnable, onDisable;

    public Module(Category c, String n, String d, boolean localOnly, boolean oneShot,
                  Consumer<MinecraftClient> tick, Consumer<MinecraftClient> on, Consumer<MinecraftClient> off) {
        category = c; name = n; description = d; this.localOnly = localOnly; this.oneShot = oneShot;
        this.tick = tick; this.onEnable = on; this.onDisable = off;
    }
    public Module withSettings(Setting... s) { settings.addAll(Arrays.asList(s)); return this; }

    public boolean isEnabled() { return enabled; }
    public boolean allowedNow(MinecraftClient mc) { return !localOnly || mc.world == null || mc.isInSingleplayer(); }

    public void setEnabled(MinecraftClient mc, boolean v) {
        if (v == enabled && !oneShot) return;
        if (v && !allowedNow(mc)) { say(mc, name + " is local-world only (singleplayer) - not enabled."); return; }
        if (oneShot) { if (v && onEnable != null) onEnable.accept(mc); return; }
        enabled = v;
        try { if (v && onEnable != null) onEnable.accept(mc); if (!v && onDisable != null) onDisable.accept(mc); }
        catch (Throwable t) { HaxClient.LOG.error("Module {} lifecycle failed", name, t); enabled = false; }
        ModuleManager.save();
    }
    public void toggle(MinecraftClient mc) { setEnabled(mc, !enabled); }

    void tick(MinecraftClient mc) {
        if (!enabled || tick == null || mc.player == null || mc.world == null) return;
        if (!allowedNow(mc)) { setEnabled(mc, false); say(mc, name + " disabled (left singleplayer)."); return; }
        try { tick.accept(mc); }
        catch (Throwable t) { HaxClient.LOG.error("Module {} crashed in tick, disabling", name, t); setEnabled(mc, false); say(mc, name + " crashed and was disabled - see log."); }
    }
    public static void say(MinecraftClient mc, String s) { if (mc.player != null) mc.player.sendMessage(Text.literal("[HAX] " + s), false); }
}
