package de.standgrabber;

import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StandGrabberClient implements ClientModInitializer {

    private static KeyMapping toggleKey;
    private static boolean enabled = false;

    private static int tick = 0;
    private static int lastActionTick = -100;
    private static int pendingStashUntil = -1;
    private static boolean warnedFull = false;
    private static final Map<Integer, Integer> lastTried = new HashMap<>();

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("standgrabber", "main"));
        toggleKey = new KeyMapping("key.standgrabber.toggle",
                InputConstants.Type.KEYBOARD, InputConstants.KEY_K, category);
        KeyMappingHelper.registerKeyMapping(toggleKey);

        ClientTickEvents.END_CLIENT_TICK.register(StandGrabberClient::onTick);
    }

           private static boolean isTarget(ItemStack s) {
        if (s.isEmpty()) return false;
        if (s.is(Items.ELYTRA)) return true;
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        if (id.endsWith("_head") || id.endsWith("_skull")) return true;
        return id.startsWith("netherite_") && (id.endsWith("_helmet")
                || id.endsWith("_chestplate") || id.endsWith("_leggings")
                || id.endsWith("_boots"));
    }
    
    }

    private static boolean isArmorStand(LivingEntity e) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals("armor_stand");
    }

    private static void onTick(Minecraft mc) {
        tick++;

        while (toggleKey.consumeClick()) {
            enabled = !enabled;
            warnedFull = false;
            if (mc.player != null) {
                mc.player.sendOverlayMessage(Component.literal(
                        enabled ? "Stand Grabber: AN" : "Stand Grabber: AUS"));
            }
        }

        if (!enabled || mc.player == null || mc.level == null || mc.gameMode == null) return;
        var screen = mc.gui.screen();
        boolean inventoryOpen = screen instanceof InventoryScreen;
        if (screen != null && !inventoryOpen) return;

        LocalPlayer p = mc.player;
        if (p.isSpectator()) return;
        MultiPlayerGameMode gm = mc.gameMode;

        // 1) Genommenes Item aus der Hand ins Inventar verschieben, damit die Hand frei wird.
        ItemStack hand = p.getMainHandItem();
        if (!hand.isEmpty()) {
                        if (inventoryOpen && isTarget(hand)) {
                int free = findFreeSlot(p);
                if (free != -1) {
                    int selected = p.getInventory().getSelectedSlot();
                    gm.handleContainerInput(p.inventoryMenu.containerId, free, selected,
                            ContainerInput.SWAP, p);
                    pendingStashUntil = -1;
                }
            }
            return;
        }

                if (inventoryOpen) return;
        if (tick - lastActionTick < 3) return;

        if (findFreeSlot(p) == -1) {
            if (!warnedFull) {
                p.sendOverlayMessage(Component.literal("Stand Grabber: Inventar voll"));
                warnedFull = true;
            }
            return;
        }
        warnedFull = false;

        // 2) Naechsten Ruestungsstaender mit Elytra / Drachenkopf suchen (keine Sichtlinienpruefung).
        double reach = p.entityInteractionRange() + 3.0 - 0.2; // Server erlaubt Reichweite + 3.0
        Vec3 eye = p.getEyePosition();
        AABB area = p.getBoundingBox().inflate(reach + 1.0);
        List<LivingEntity> stands = mc.level.getEntitiesOfClass(LivingEntity.class, area,
                StandGrabberClient::isArmorStand);

        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        EquipmentSlot bestSlot = null;

        for (LivingEntity stand : stands) {
            Integer last = lastTried.get(stand.getId());
            if (last != null && tick - last < 10) continue;

            double d = stand.getBoundingBox().distanceToSqr(eye);
            if (d > reach * reach || d >= bestDist) continue;

                        EquipmentSlot slot = null;
            for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.CHEST,
                    EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                if (isTarget(stand.getItemBySlot(s))) { slot = s; break; }
            }
            if (slot == null) continue;

            best = stand;
            bestDist = d;
            bestSlot = slot;
        }

        if (best == null) return;

        boolean small = best.getBbHeight() < 1.5;
                double dTarget = switch (bestSlot) {
            case CHEST -> small ? 1.5 : 1.2;
            case LEGS -> small ? 1.0 : 0.6;
            case FEET -> small ? 0.5 : 0.3;
            default -> small ? 1.95 : 1.7;
        };

        Vec3 hit = best.position().add(0.0, y, 0.0);
        gm.interact(p, best, new EntityHitResult(best, hit), InteractionHand.MAIN_HAND);

        lastTried.put(best.getId(), tick);
        if (lastTried.size() > 200) lastTried.clear();
        lastActionTick = tick;
        pendingStashUntil = tick + 10;
    }

    private static int findFreeSlot(LocalPlayer p) {
        for (int i = 9; i <= 35; i++) {
            if (p.getInventory().getItem(i).isEmpty()) return i;
        }
        return -1;
    }
}
