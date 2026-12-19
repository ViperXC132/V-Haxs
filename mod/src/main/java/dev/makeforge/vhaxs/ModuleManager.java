package dev.makeforge.vhaxs;
import net.minecraft.client.MinecraftClient;
import java.util.*;

public final class ModuleManager {
    public static final List<Module> ALL = new ArrayList<>();
    public static void init() { Modules.registerAll(ALL); Set<String> on = Config.load();
        MinecraftClient mc = MinecraftClient.getInstance();
        for (Module m : ALL) if (!m.oneShot && on.contains(m.name)) m.setEnabled(mc, true); }
    public static void tick(MinecraftClient mc) { for (Module m : ALL) m.tick(mc); }
    public static void save() { Config.save(ALL.stream().filter(Module::isEnabled).map(m -> m.name).toList()); }
    public static void disableAll(MinecraftClient mc) { for (Module m : ALL) m.setEnabled(mc, false); }
}
