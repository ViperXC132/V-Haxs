package dev.makeforge.vhaxs.mixin;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Narrow access to vanilla's own input handlers; preserves normal attack/use behavior. */
@Mixin(MinecraftClient.class)
public interface MinecraftClientInvoker {
    @Invoker("doAttack")
    boolean vhaxs$doAttack();

    @Invoker("doItemUse")
    void vhaxs$doItemUse();
}
