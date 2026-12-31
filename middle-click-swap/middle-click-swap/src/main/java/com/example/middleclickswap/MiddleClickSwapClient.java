package com.example.middleclickswap;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class MiddleClickSwapClient implements ClientModInitializer {
    private static final String MOD_ID = "middleclickswap";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final Path CONFIG =
            FabricLoader.getInstance().getConfigDir().resolve("middleclickswap.properties");

    // Middle mouse button is 2 in GLFW numbering (left 0, right 1, middle 2).
    private static final int MIDDLE_MOUSE_BUTTON = 2;

    private static KeyMapping triggerKey;

    private int swapSlot = 2;     // 1-9 as numbered on screen
    private int returnSlot = 1;   // 1-9 as numbered on screen
    private long delayMs = 10;
    private boolean debug = true;

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "middleclickswap-timer");
        thread.setDaemon(true);
        return thread;
    });

    @Override
    public void onInitializeClient() {
        loadConfig();

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main"));
        triggerKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.middleclickswap.trigger",
                InputConstants.Type.MOUSE,
                MIDDLE_MOUSE_BUTTON,
                category));

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void onTick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null) {
            return;
        }
        // Vanilla only registers world clicks while no screen is open, so no screen check here.
        while (triggerKey.consumeClick()) {
            doSwapHit(mc, player);
        }
    }

    private void doSwapHit(Minecraft mc, LocalPlayer player) {
        HitResult hit = mc.hitResult;
        if (!(hit instanceof EntityHitResult entityHit)) {
            if (debug) {
                player.sendSystemMessage(Component.literal("[Swap] key pressed, but no entity targeted"));
            }
            return;
        }
        Entity target = entityHit.getEntity();

        // Select the swap slot, then attack: vanilla syncs the slot before the attack packet.
        player.getInventory().setSelectedSlot(swapSlot - 1);
        mc.gameMode.attack(player, target);
        player.swing(InteractionHand.MAIN_HAND);

        if (debug) {
            player.sendSystemMessage(Component.literal("[Swap] hit with slot " + swapSlot));
        }

        int back = returnSlot - 1;
        scheduler.schedule(() -> mc.execute(() -> returnToSlot(mc, back)), delayMs, TimeUnit.MILLISECONDS);
    }

    private static void returnToSlot(Minecraft mc, int zeroBasedSlot) {
        LocalPlayer player = mc.player;
        if (player == null || player.connection == null) {
            return;
        }
        player.getInventory().setSelectedSlot(zeroBasedSlot);
        player.connection.send(new ServerboundSetCarriedItemPacket(zeroBasedSlot));
    }

    private static int clampSlot(int slot) {
        return Math.max(1, Math.min(9, slot));
    }

    private void loadConfig() {
        if (!Files.exists(CONFIG)) {
            saveConfig();
            return;
        }
        try (InputStream in = Files.newInputStream(CONFIG)) {
            Properties props = new Properties();
            props.load(in);
            swapSlot = clampSlot(Integer.parseInt(props.getProperty("swapSlot", "2").trim()));
            returnSlot = clampSlot(Integer.parseInt(props.getProperty("returnSlot", "1").trim()));
            delayMs = Math.max(0L, Long.parseLong(props.getProperty("delayMs", "10").trim()));
            debug = Boolean.parseBoolean(props.getProperty("debug", "true").trim());
        } catch (IOException | NumberFormatException e) {
            LOGGER.error("Could not read {}, using defaults", CONFIG, e);
        }
    }

    private void saveConfig() {
        Properties props = new Properties();
        props.setProperty("swapSlot", Integer.toString(swapSlot));
        props.setProperty("returnSlot", Integer.toString(returnSlot));
        props.setProperty("delayMs", Long.toString(delayMs));
        props.setProperty("debug", Boolean.toString(debug));
        try (OutputStream out = Files.newOutputStream(CONFIG)) {
            props.store(out, "Middle Click Swap - slots 1-9, delayMs before swapping back, debug shows chat messages");
        } catch (IOException e) {
            LOGGER.error("Could not write {}", CONFIG, e);
        }
    }
}
