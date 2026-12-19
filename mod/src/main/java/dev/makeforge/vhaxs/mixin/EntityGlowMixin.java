package dev.makeforge.vhaxs.mixin;

import dev.makeforge.vhaxs.Modules;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Client-side outline override; avoids mutating tracked entity flags that servers overwrite. */
@Mixin(Entity.class)
public abstract class EntityGlowMixin {
    @Inject(method = "isGlowing", at = @At("HEAD"), cancellable = true)
    private void vhaxs$forceGlow(CallbackInfoReturnable<Boolean> cir) {
        if (Modules.shouldGlow((Entity) (Object) this)) cir.setReturnValue(true);
    }
}
