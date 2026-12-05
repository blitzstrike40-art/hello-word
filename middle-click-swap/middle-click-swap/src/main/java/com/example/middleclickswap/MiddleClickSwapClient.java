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
import net.minecraft.text.Text;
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
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Middle Click Swap (Minecraft 1.21.11, Fabric)
 *
 * Press the key (default: middle mouse) while looking at an entity:
 *   swap to slot 2 + attack (left click) at the same time,
 *   then delayMs later (default 10 ms) swap back to slot 1.
 *
 * Config: config/middleclickswap.properties (swapSlot, returnSlot, delayMs, debug)
 * Key:    Options > Controls > Middle Click Swap
 */
public class MiddleClickSwapClient implements ClientModInitializer {
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("middleclickswap.properties");

    private static KeyBinding triggerKey;

    private int swapSlot = 2;
    private int returnSlot = 1;
    private long delayMs = 50;
    private boolean debug = true; // shows a short message on the action bar; set false once it works

  // 50 ms = 1 game tick; timer still used to avoid racing the next tick's own packets 
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "middleclickswap-timer");
        t.setDaemon(true);
        return t;
    });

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
        if (!(hit instanceof EntityHitResult entityHit)) {
            if (debug) player.sendMessage(Text.literal("[Swap] key pressed, but no entity targeted"), true);
            return;
        }
        Entity target = entityHit.getEntity();

        // swap to slot 2 and attack in the same tick
        player.getInventory().setSelectedSlot(swapSlot - 1);
        // attackEntity() syncs the selected slot to the server before the attack packet
        client.interactionManager.attackEntity(player, target);
        player.swingHand(Hand.MAIN_HAND);
        if (debug) player.sendMessage(Text.literal("[Swap] hit with slot " + swapSlot), true);

        // swap back to slot 1 after the delay
        final int back = returnSlot - 1;
        scheduler.schedule(() -> client.execute(() -> {
            ClientPlayerEntity p = client.player;
            if (p == null || p.networkHandler == null) return;
            p.getInventory().setSelectedSlot(back);
            p.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(back));
        }), delayMs, TimeUnit.MILLISECONDS);
    }

    private static int clampSlot(int s) { return Math.max(1, Math.min(9, s)); }

    private void loadConfig() {
        if (!Files.exists(CONFIG)) { saveConfig(); return; }
        try (InputStream in = Files.newInputStream(CONFIG)) {
            Properties p = new Properties();
            p.load(in);
            swapSlot = clampSlot(Integer.parseInt(p.getProperty("swapSlot", "2").trim()));
            returnSlot = clampSlot(Integer.parseInt(p.getProperty("returnSlot", "1").trim()));
            delayMs = Math.max(0, Long.parseLong(p.getProperty("delayMs", "10").trim()));
            debug = Boolean.parseBoolean(p.getProperty("debug", "true").trim());
        } catch (IOException | NumberFormatException e) {
            e.printStackTrace();
        }
    }

    private void saveConfig() {
        Properties p = new Properties();
        p.setProperty("swapSlot", Integer.toString(swapSlot));
        p.setProperty("returnSlot", Integer.toString(returnSlot));
        p.setProperty("delayMs", Long.toString(delayMs));
        p.setProperty("debug", Boolean.toString(debug));
        try (OutputStream out = Files.newOutputStream(CONFIG)) {
            p.store(out, "Middle Click Swap - slots 1-9, delayMs before swapping back, debug shows action bar messages");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
