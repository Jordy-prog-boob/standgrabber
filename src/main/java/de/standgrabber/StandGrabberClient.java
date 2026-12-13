package de.standgrabber;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Nimmt automatisch Elytren (Brust) und Drachenköpfe (Kopf) von Rüstungsständern.
 * Taste K schaltet die Mod an/aus (in den Steuerungseinstellungen änderbar).
 * Es wird keine Sichtlinie geprüft, also funktioniert es auch durch Wände.
 * Die Reichweite bleibt die normale Interaktionsreichweite des Spiels.
 */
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
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category);
        KeyMappingHelper.registerKeyMapping(toggleKey);

        ClientTickEvents.END_CLIENT_TICK.register(StandGrabberClient::onTick);
    }

    private static boolean isTarget(ItemStack s) {
        return s.is(Items.ELYTRA) || s.is(Items.DRAGON_HEAD);
    }

    private static void onTick(Minecraft mc) {
        tick++;

        while (toggleKey.consumeClick()) {
            enabled = !enabled;
            warnedFull = false;
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.literal(
                        enabled ? "Stand Grabber: AN" : "Stand Grabber: AUS"), true);
            }
        }

        if (!enabled || mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (mc.screen != null) return;

        LocalPlayer p = mc.player;
        if (p.isSpectator()) return;
        MultiPlayerGameMode gm = mc.gameMode;

        // 1) Gerade genommenes Item aus der Hand ins Inventar verschieben, damit die Hand frei wird.
        ItemStack hand = p.getMainHandItem();
        if (!hand.isEmpty()) {
            if (tick <= pendingStashUntil && isTarget(hand)) {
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

        if (tick - lastActionTick < 3) return;

        // 2) Nächsten Rüstungsständer mit Elytra / Drachenkopf suchen (ohne Sichtlinienprüfung).
        if (findFreeSlot(p) == -1) {
            if (!warnedFull) {
                p.displayClientMessage(Component.literal("Stand Grabber: Inventar voll"), true);
                warnedFull = true;
            }
            return;
        }
        warnedFull = false;

        double reach = p.entityInteractionRange() + 1.0 - 0.15; // Server erlaubt Reichweite + 1.0
        Vec3 eye = p.getEyePosition();
        AABB area = p.getBoundingBox().inflate(reach + 1.0);
        List<LivingEntity> stands = mc.level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e.getType() == EntityType.ARMOR_STAND);

        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        EquipmentSlot bestSlot = null;

        for (LivingEntity stand : stands) {
            Integer last = lastTried.get(stand.getId());
            if (last != null && tick - last < 10) continue;

            double d = stand.getBoundingBox().distanceToSqr(eye);
            if (d > reach * reach || d >= bestDist) continue;

            EquipmentSlot slot = null;
            if (isTarget(stand.getItemBySlot(EquipmentSlot.CHEST))) slot = EquipmentSlot.CHEST;
            else if (isTarget(stand.getItemBySlot(EquipmentSlot.HEAD))) slot = EquipmentSlot.HEAD;
            if (slot == null) continue;

            best = stand;
            bestDist = d;
            bestSlot = slot;
        }

        if (best == null) return;

        // Y-Position des "Klicks" so wählen, dass der Rüstungsständer den richtigen Slot nimmt.
        boolean small = best.getBbHeight() < 1.5;
        double dTarget = bestSlot == EquipmentSlot.CHEST ? (small ? 1.5 : 1.2) : (small ? 1.95 : 1.7);
        double y = small ? dTarget / 2.0 : dTarget;

        Vec3 hit = best.position().add(0.0, y, 0.0);
        gm.interactAt(p, best, new EntityHitResult(best, hit), InteractionHand.MAIN_HAND);

        lastTried.put(best.getId(), tick);
        if (lastTried.size() > 200) lastTried.clear();
        lastActionTick = tick;
        pendingStashUntil = tick + 10;
    }

    /** Freier Slot im Haupt-Inventar (Menü-Slots 9-35). */
    private static int findFreeSlot(LocalPlayer p) {
        for (int i = 9; i <= 35; i++) {
            if (p.getInventory().getItem(i).isEmpty()) return i;
        }
        return -1;
    }
}
