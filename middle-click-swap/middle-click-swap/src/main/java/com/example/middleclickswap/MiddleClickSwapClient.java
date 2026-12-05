package com.example.middleclickswap;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Middle Click Swap (Minecraft 1.21.11, Fabric)
 *
 * Middle click (rebindable) while looking at an entity:
 *   swap to slot 2 -> attack (left click) -> swap back to slot 1, all in the same tick.
 *
 * Config: config/middleclickswap.properties  (swapSlot, returnSlot; hotbar numbers 1-9)
 * Key:    Options > Controls > Middle Click Swap
 */
public class MiddleClickSwapClient implements ClientModInitializer {
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("middleclickswap.properties");

    private static KeyBinding triggerKey;

    private int swapSlot = 2;
    private int returnSlot = 1;

    @Override
    public void onInitializeClient() {
        loadConfig();

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("middleclickswap", "main"));
        triggerKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.middleclickswap.trigger", InputUtil.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_MIDDLE, category));

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void onTick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.interactionManager == null) {
            while (triggerKey.wasPressed()) { }
            return;
        }
        while (triggerKey.wasPressed()) {
            if (client.currentScreen != null) continue;
            doSwapHit(client, player);
        }
    }

    private void doSwapHit(MinecraftClient client, ClientPlayerEntity player) {
        HitResult hit = client.crosshairTarget;
        if (!(hit instanceof EntityHitResult entityHit)) return;
        Entity target = entityHit.getEntity();

        // swap to slot 2
        player.getInventory().setSelectedSlot(swapSlot - 1);
        // attackEntity() syncs the selected slot to the server before the attack packet
        client.interactionManager.attackEntity(player, target);
        player.swingHand(Hand.MAIN_HAND);

        // swap back to slot 1 right away
        int back = returnSlot - 1;
        player.getInventory().setSelectedSlot(back);
        if (player.networkHandler != null) {
            player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(back));
        }
    }

    private static int clampSlot(int s) { return Math.max(1, Math.min(9, s)); }

    private void loadConfig() {
        if (!Files.exists(CONFIG)) { saveConfig(); return; }
        try (InputStream in = Files.newInputStream(CONFIG)) {
            Properties p = new Properties();
            p.load(in);
            swapSlot = clampSlot(Integer.parseInt(p.getProperty("swapSlot", "2").trim()));
            returnSlot = clampSlot(Integer.parseInt(p.getProperty("returnSlot", "1").trim()));
        } catch (IOException | NumberFormatException e) {
            e.printStackTrace();
        }
    }

    private void saveConfig() {
        Properties p = new Properties();
        p.setProperty("swapSlot", Integer.toString(swapSlot));
        p.setProperty("returnSlot", Integer.toString(returnSlot));
        try (OutputStream out = Files.newOutputStream(CONFIG)) {
            p.store(out, "Middle Click Swap - hotbar slots 1-9");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
