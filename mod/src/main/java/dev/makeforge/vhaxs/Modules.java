package dev.makeforge.vhaxs;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.*;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.effect.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.entity.ItemEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.*;
import net.minecraft.util.math.*;
import java.util.List;
import java.util.function.*;
import org.lwjgl.glfw.GLFW;
import dev.makeforge.vhaxs.mixin.MinecraftClientInvoker;
import static dev.makeforge.vhaxs.Category.*;

/** All built-in modules. "local" = refuses to run outside singleplayer (combat/movement exploits an anticheat would flag). */
public final class Modules {
    private static Module m(Category c, String n, String d, boolean local, Consumer<MinecraftClient> tick) { return new Module(c, n, d, local, false, tick, null, null); }
    private static Module m(Category c, String n, String d, boolean local, Consumer<MinecraftClient> tick, Consumer<MinecraftClient> on, Consumer<MinecraftClient> off) { return new Module(c, n, d, local, false, tick, on, off); }

    private static boolean moving(MinecraftClient mc) { var o = mc.options; return o.forwardKey.isPressed() || o.backKey.isPressed() || o.leftKey.isPressed() || o.rightKey.isPressed(); }
    private static Module glowMod(String n, String d, Predicate<Entity> f) {
        return m(RENDER, n, d + " (client-side outline)", false, null);
    }
    public static boolean shouldGlow(Entity entity) {
        if (entity == null || entity == MinecraftClient.getInstance().player) return false;
        for (Module module : ModuleManager.ALL) {
            if (!module.isEnabled()) continue;
            if (module.name.equals("MobGlow") && entity instanceof MobEntity) return true;
            if (module.name.equals("PlayerGlow") && entity instanceof PlayerEntity) return true;
            if (module.name.equals("ItemGlow") && entity instanceof ItemEntity) return true;
        }
        return false;
    }
    private static void attack(MinecraftClient mc, Entity e) { mc.interactionManager.attackEntity(mc.player, e); mc.player.swingHand(Hand.MAIN_HAND); }
    private static Entity nearestMonster(MinecraftClient mc, double r) {
        Entity best = null; double bd = r * r;
        for (Entity e : mc.world.getEntities()) if (e instanceof Monster && e instanceof LivingEntity le && le.isAlive()) { double d = mc.player.squaredDistanceTo(e); if (d < bd) { bd = d; best = e; } }
        return best; }
    private static int foodSlot(MinecraftClient mc) { for (int i = 0; i < 9; i++) if (mc.player.getInventory().getStack(i).get(DataComponentTypes.FOOD) != null) return i; return -1; }
    private static double armorScore(ItemStack s) { var a = s.get(DataComponentTypes.ATTRIBUTE_MODIFIERS); if (a == null) return -1; double v = 0;
            for (var m : a.modifiers()) if (m.attribute().value() == net.minecraft.entity.attribute.EntityAttributes.ARMOR.value()) v += m.modifier().value(); return v > 0 ? v : -1; }

    // Adjustable values, changed live from the ClickGUI. Not persisted across restarts (yet).
    static double speedMult = 1.2, flightSpeed = 0.3, killAuraRange = 3.0;
    static int nukerRange = 2, autoEatThreshold = 16, antiAfkInterval = 900;
    static int leftClickCps = 8, rightClickCps = 8, zoomFov = 35;
    private static Integer previousFov;
    private static Boolean previousHud, previousEntityShadows;
    private static Double previousFovEffects;
    private static Boolean previousSmoothCamera;

    private static boolean wasJump; private static boolean eating; private static int afk; private static boolean deathShown;
    private static double leftClickAccumulator, rightClickAccumulator;

    private static void autoClick(MinecraftClient mc, int button, int cps, boolean left) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.currentScreen != null || mc.getWindow() == null) return;
        if (GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), button) != GLFW.GLFW_PRESS) {
            if (left) leftClickAccumulator = 0; else rightClickAccumulator = 0;
            return;
        }
        if (left) {
            leftClickAccumulator += Math.max(1, Math.min(15, cps)) / 20.0;
            while (leftClickAccumulator >= 1.0) { ((MinecraftClientInvoker) (Object) mc).vhaxs$doAttack(); leftClickAccumulator -= 1.0; }
        } else {
            rightClickAccumulator += Math.max(1, Math.min(15, cps)) / 20.0;
            while (rightClickAccumulator >= 1.0) { ((MinecraftClientInvoker) (Object) mc).vhaxs$doItemUse(); rightClickAccumulator -= 1.0; }
        }
    }

    static void registerAll(List<Module> L) {
        // ---- Combat (singleplayer-only automation) ----
        L.add(m(COMBAT, "KillAura", "Attacks nearest hostile mob within range when attack cooldown is ready", true, mc -> {
            if (mc.player.getAttackCooldownProgress(0.5f) < 0.95f) return; Entity t = nearestMonster(mc, killAuraRange); if (t != null) attack(mc, t); })
            .withSettings(new Module.Setting("Range", 2, 6, 0.5, false, () -> killAuraRange, v -> killAuraRange = v)));
        L.add(m(COMBAT, "TriggerBot", "Attacks the entity under your crosshair when cooldown is ready", true, mc -> {
            if (mc.player.getAttackCooldownProgress(0.5f) < 0.95f) return;
            if (mc.crosshairTarget instanceof EntityHitResult r && r.getEntity() instanceof LivingEntity) attack(mc, r.getEntity()); }));
        // ---- Movement ----
        L.add(m(MOVEMENT, "Sprint", "Always sprint while moving forward", false, mc -> {
            if (mc.options.forwardKey.isPressed() && !mc.player.horizontalCollision && !mc.player.isSneaking()) mc.player.setSprinting(true); }));
        L.add(m(MOVEMENT, "Flight", "Creative-style flight via velocity (Jump up / Sneak down)", true, mc -> {
            var o = mc.options; var p = mc.player; double yaw = Math.toRadians(p.getYaw());
            double f = (o.forwardKey.isPressed() ? 1 : 0) - (o.backKey.isPressed() ? 1 : 0), s = (o.leftKey.isPressed() ? 1 : 0) - (o.rightKey.isPressed() ? 1 : 0);
            double vy = o.jumpKey.isPressed() ? flightSpeed : o.sneakKey.isPressed() ? -flightSpeed : 0;
            p.setVelocity((-Math.sin(yaw) * f + Math.cos(yaw) * s) * flightSpeed, vy, (Math.cos(yaw) * f + Math.sin(yaw) * s) * flightSpeed); p.fallDistance = 0; })
            .withSettings(new Module.Setting("Speed", 0.2, 1.5, 0.1, false, () -> flightSpeed, v -> flightSpeed = v)));
        L.add(m(MOVEMENT, "Speed", "Boosts ground speed", true, mc -> {
            if (mc.player.isOnGround() && moving(mc)) { Vec3d v = mc.player.getVelocity(); mc.player.setVelocity(v.x * speedMult, v.y, v.z * speedMult); } })
            .withSettings(new Module.Setting("Multiplier", 1.0, 3.0, 0.1, false, () -> speedMult, v -> speedMult = v)));
        L.add(m(MOVEMENT, "BunnyHop", "Auto-jump while moving", false, mc -> { if (mc.player.isOnGround() && moving(mc)) mc.player.jump(); }));
        L.add(m(MOVEMENT, "HighJump", "Much higher jumps", true, mc -> {
            if (mc.options.jumpKey.isPressed() && mc.player.isOnGround()) { Vec3d v = mc.player.getVelocity(); mc.player.setVelocity(v.x, 0.9, v.z); } }));
        L.add(m(MOVEMENT, "Glide", "Slows your fall", false, mc -> { Vec3d v = mc.player.getVelocity(); if (!mc.player.isOnGround() && v.y < -0.1) mc.player.setVelocity(v.x, -0.1, v.z); }));
        L.add(m(MOVEMENT, "AutoWalk", "Holds the forward key", false, mc -> mc.options.forwardKey.setPressed(true), null, mc -> mc.options.forwardKey.setPressed(false)));
        L.add(m(MOVEMENT, "Sneak", "Holds the sneak key", false, mc -> mc.options.sneakKey.setPressed(true), null, mc -> mc.options.sneakKey.setPressed(false)));
        L.add(m(MOVEMENT, "AirJump", "Jump again in mid-air", true, mc -> {
            boolean j = mc.options.jumpKey.isPressed(); if (j && !wasJump && !mc.player.isOnGround()) { Vec3d v = mc.player.getVelocity(); mc.player.setVelocity(v.x, 0.42, v.z); } wasJump = j; }));
        // ---- Render (client-side only) ----
        L.add(m(RENDER, "Fullbright", "Client gamma brightness (no potion effect)", false,
            null, mc -> { if (mc.options != null) mc.options.getGamma().setValue(1.0); }, null));
        L.add(glowMod("MobGlow", "Outline all mobs", e -> e instanceof MobEntity));
        L.add(glowMod("PlayerGlow", "Outline other players", e -> e instanceof PlayerEntity));
        L.add(glowMod("ItemGlow", "Outline dropped items", e -> e instanceof ItemEntity));
        L.add(m(RENDER, "Zoom", "Sets a lower field of view for a closer view", false,
            mc -> { if (mc.options != null) mc.options.getFov().setValue(zoomFov); },
            mc -> { previousFov = mc.options.getFov().getValue(); mc.options.getFov().setValue(zoomFov); },
            mc -> { if (previousFov != null) mc.options.getFov().setValue(previousFov); })
            .withSettings(new Module.Setting("FOV", 20, 70, 5, true, () -> zoomFov, v -> zoomFov = (int) v)));
        L.add(m(RENDER, "HideHUD", "Hides the vanilla HUD; toggle off to restore it", false, null,
            mc -> { previousHud = mc.options.hudHidden; mc.options.hudHidden = true; },
            mc -> { if (previousHud != null) mc.options.hudHidden = previousHud; }));
        L.add(m(RENDER, "NoEntityShadows", "Disables entity shadows client-side", false, null,
            mc -> { previousEntityShadows = mc.options.getEntityShadows().getValue(); mc.options.getEntityShadows().setValue(false); },
            mc -> { if (previousEntityShadows != null) mc.options.getEntityShadows().setValue(previousEntityShadows); }));
        L.add(m(RENDER, "ReducedFOVEffects", "Reduces camera FOV distortion effects", false, null,
            mc -> { previousFovEffects = mc.options.getFovEffectScale().getValue(); mc.options.getFovEffectScale().setValue(0.0); },
            mc -> { if (previousFovEffects != null) mc.options.getFovEffectScale().setValue(previousFovEffects); }));
        L.add(m(RENDER, "SmoothCamera", "Enables smooth camera movement", false, null,
            mc -> { previousSmoothCamera = mc.options.smoothCameraEnabled; mc.options.smoothCameraEnabled = true; },
            mc -> { if (previousSmoothCamera != null) mc.options.smoothCameraEnabled = previousSmoothCamera; }));
        L.add(new Module(RENDER, "PerspectiveCycle", "Cycles first-person and third-person views once", false, true,
            null, mc -> mc.options.setPerspective(mc.options.getPerspective().next()), null));
        // ---- Input ----
        L.add(m(COMBAT, "Left AutoClicker", "Repeats normal attack input while left mouse is held", false,
            mc -> autoClick(mc, GLFW.GLFW_MOUSE_BUTTON_LEFT, leftClickCps, true))
            .withSettings(new Module.Setting("CPS", 1, 15, 1, true, () -> leftClickCps, v -> leftClickCps = (int) v)));
        L.add(m(COMBAT, "Right AutoClicker", "Repeats normal use-item input while right mouse is held", false,
            mc -> autoClick(mc, GLFW.GLFW_MOUSE_BUTTON_RIGHT, rightClickCps, false))
            .withSettings(new Module.Setting("CPS", 1, 15, 1, true, () -> rightClickCps, v -> rightClickCps = (int) v)));
        // ---- Player ----
        L.add(m(PLAYER, "AutoRespawn", "Respawns instantly on the death screen", false, mc -> { if (mc.currentScreen instanceof DeathScreen) mc.player.requestRespawn(); }));
        L.add(m(PLAYER, "AutoEat", "Eats food from the hotbar when hunger is below the threshold", false, mc -> {
            if (mc.currentScreen != null) return; int food = mc.player.getHungerManager().getFoodLevel();
            if (food < autoEatThreshold && !eating) { int s = foodSlot(mc); if (s >= 0) { mc.player.getInventory().setSelectedSlot(s); eating = true; } }
            if (eating) mc.options.useKey.setPressed(true);
            if (eating && (food >= 20 || foodSlot(mc) < 0)) { eating = false; mc.options.useKey.setPressed(false); } },
            null, mc -> { eating = false; mc.options.useKey.setPressed(false); })
            .withSettings(new Module.Setting("Threshold", 0, 20, 1, true, () -> autoEatThreshold, v -> autoEatThreshold = (int) v)));
        L.add(m(PLAYER, "AutoTool", "Selects the fastest hotbar tool for the block you mine", false, mc -> {
            if (!mc.options.attackKey.isPressed() || !(mc.crosshairTarget instanceof BlockHitResult r) || r.getType() != HitResult.Type.BLOCK) return;
            BlockState st = mc.world.getBlockState(r.getBlockPos()); int best = -1; float bs = 1f;
            for (int i = 0; i < 9; i++) { ItemStack is = mc.player.getInventory().getStack(i); float sp = is.getMiningSpeedMultiplier(st); if (sp > bs) { bs = sp; best = i; } }
            if (best >= 0) mc.player.getInventory().setSelectedSlot(best); }));
        L.add(m(PLAYER, "AutoArmor", "Equips one better armor piece using the correct player-inventory slot mapping", false, mc -> {
            var inv = mc.player.getInventory();
            if (!mc.player.currentScreenHandler.getCursorStack().isEmpty()) return;
            EquipmentSlot[] slots = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
            for (EquipmentSlot slot : slots) {
                ItemStack worn = mc.player.getEquippedStack(slot);
                double bestScore = armorScore(worn);
                int bestInvIdx = -1;
                for (int i = 0; i < inv.size(); i++) {
                    ItemStack candidate = inv.getStack(i);
                    var equip = candidate.get(DataComponentTypes.EQUIPPABLE);
                    if (equip == null || equip.slot() != slot) continue;
                    double score = armorScore(candidate);
                    if (score > bestScore) { bestScore = score; bestInvIdx = i; }
                }
                if (bestInvIdx >= 0) {
                    int sourceSlot = bestInvIdx < 9 ? 36 + bestInvIdx : bestInvIdx;
                    int armorSlot = 10 - slot.getEntitySlotId();
                    int syncId = mc.player.currentScreenHandler.syncId;
                    mc.interactionManager.clickSlot(syncId, sourceSlot, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, mc.player);
                    mc.interactionManager.clickSlot(syncId, armorSlot, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, mc.player);
                    mc.interactionManager.clickSlot(syncId, sourceSlot, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, mc.player);
                    return;
                }
            } }));
        L.add(m(PLAYER, "AntiAFK", "Swings and jumps periodically", false, mc -> { if (++afk >= antiAfkInterval) { afk = 0; mc.player.swingHand(Hand.MAIN_HAND); if (mc.player.isOnGround()) mc.player.jump(); } })
            .withSettings(new Module.Setting("Interval (ticks)", 100, 2000, 100, true, () -> antiAfkInterval, v -> antiAfkInterval = (int) v)));
        // ---- World ----
        L.add(m(WORLD, "Nuker", "Breaks one nearby block per tick within range", true, mc -> {
            BlockPos o = mc.player.getBlockPos();
            for (BlockPos p : BlockPos.iterateOutwards(o, nukerRange, nukerRange, nukerRange)) { BlockState s = mc.world.getBlockState(p);
                if (s.isAir() || !s.getFluidState().isEmpty() || s.getHardness(mc.world, p) < 0) continue;
                mc.interactionManager.updateBlockBreakingProgress(p, Direction.UP); mc.player.swingHand(Hand.MAIN_HAND); return; } })
            .withSettings(new Module.Setting("Range", 1, 6, 1, true, () -> nukerRange, v -> nukerRange = (int) v)));
        L.add(m(WORLD, "AutoMine", "Holds the attack key", false, mc -> mc.options.attackKey.setPressed(true), null, mc -> mc.options.attackKey.setPressed(false)));
        L.add(m(WORLD, "ClearWeather", "Hides rain and thunder client-side", false, mc -> { mc.world.setRainGradient(0f); mc.world.setThunderGradient(0f); }));
        // ---- Utility ----
        L.add(m(UTILITY, "DeathCoords", "Prints your coordinates in chat when you die", false, mc -> {
            boolean d = mc.currentScreen instanceof DeathScreen; if (d && !deathShown) Module.say(mc, "You died at " + mc.player.getBlockPos().toShortString()); deathShown = d; }));
        L.add(new Module(UTILITY, "Panic", "Disables every module (click to run)", false, true, null, ModuleManager::disableAll, null));
    }
}
