package dev.makeforge.vhaxs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import java.util.function.Consumer;

public class Module {
    public final String name, description; public final Category category;
    public final boolean localOnly, oneShot;
    private boolean enabled;
    private final Consumer<MinecraftClient> tick, onEnable, onDisable;

    public Module(Category c, String n, String d, boolean localOnly, boolean oneShot,
                  Consumer<MinecraftClient> tick, Consumer<MinecraftClient> on, Consumer<MinecraftClient> off) {
        category = c; name = n; description = d; this.localOnly = localOnly; this.oneShot = oneShot;
        this.tick = tick; this.onEnable = on; this.onDisable = off;
    }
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
