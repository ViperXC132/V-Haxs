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
            // Single source of truth for Right Shift: this tick-poll both opens AND closes the GUI.
            // (Previously the screen's own keyPressed also closed on the same physical press, causing an open+close flicker.)
            boolean down = GLFW.glfwGetKey(mc.getWindow().getHandle(), GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
            if (down && !wasDown) {
                if (mc.currentScreen instanceof ClickGui) mc.setScreen(null);
                else if (mc.currentScreen == null) mc.setScreen(new ClickGui());
            }
            wasDown = down;
        });
        LOG.info("HAX loaded with {} modules", ModuleManager.ALL.size());
    }
}
