package dev.makeforge.vhaxs;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.lwjgl.glfw.GLFW;
import org.slf4j.*;

public class HaxClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("HAX");
    private boolean wasDown;
    @Override public void onInitializeClient() {
        ModuleManager.init();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            ModuleManager.tick(mc);
            boolean down = GLFW.glfwGetKey(mc.getWindow().getHandle(), GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
            if (down && !wasDown && mc.currentScreen == null) mc.setScreen(new ClickGui());
            wasDown = down;
        });
        LOG.info("HAX loaded with {} modules", ModuleManager.ALL.size());
    }
}
