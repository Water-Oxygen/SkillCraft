package com.wateroxygen.skillcraft.client;

import com.wateroxygen.skillcraft.network.FlightInputPayload;
import com.wateroxygen.skillcraft.network.SkillActionPayload;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.world.phys.BlockHitResult;

/** Client-only controls. Defaults can be rebound in Minecraft's Controls menu. */
@EventBusSubscriber(modid = "skillcraft", value = Dist.CLIENT)
public final class ClientControls {
    private static final KeyMapping.Category CATEGORY =
        new KeyMapping.Category(Identifier.fromNamespaceAndPath("skillcraft", "skills"));

    private static final KeyMapping DODGE = new KeyMapping("key.skillcraft.dodge", InputConstants.KEY_X, CATEGORY);
    private static final KeyMapping FLIGHT = new KeyMapping("key.skillcraft.flight_wing", InputConstants.KEY_Z, CATEGORY);
    private static final KeyMapping HEAL = new KeyMapping("key.skillcraft.heal", InputConstants.KEY_C, CATEGORY);
    private static final KeyMapping INVISIBILITY = new KeyMapping("key.skillcraft.invisibility", InputConstants.KEY_V, CATEGORY);
    private static final KeyMapping SHIELD = new KeyMapping("key.skillcraft.shield", InputConstants.KEY_B, CATEGORY);
    private static final KeyMapping REWIND = new KeyMapping("key.skillcraft.rewind", InputConstants.KEY_N, CATEGORY);
    private static final KeyMapping SETTINGS = new KeyMapping("key.skillcraft.settings", InputConstants.KEY_G, CATEGORY);
    private static final KeyMapping FLIGHT_DASH = new KeyMapping("key.skillcraft.flight_dash", InputConstants.KEY_R, CATEGORY);
    private static final KeyMapping THUNDER = new KeyMapping("key.skillcraft.thunder", InputConstants.KEY_M, CATEGORY);
    private static final KeyMapping TELEPORT = new KeyMapping("key.skillcraft.teleport", InputConstants.KEY_P, CATEGORY);

    private static FlightInputPayload lastFlightInput = new FlightInputPayload(false, false, false, false, false);

    private ClientControls() {}

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(DODGE);
        event.register(FLIGHT);
        event.register(HEAL);
        event.register(INVISIBILITY);
        event.register(SHIELD);
        event.register(REWIND);
        event.register(SETTINGS);
        event.register(FLIGHT_DASH);
        event.register(THUNDER);
        event.register(TELEPORT);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ClientControls::onClientTick);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            lastFlightInput = new FlightInputPayload(false, false, false, false, false);
            return;
        }

        if (minecraft.gui.screen() == null) {
            sendIfPressed(DODGE, "use:dodge");
            if (FLIGHT.consumeClick()) {
                ClientPacketDistributor.sendToServer(new SkillActionPayload("use:flight_wing"));
            }
            if (FLIGHT_DASH.consumeClick()) {
                ClientPacketDistributor.sendToServer(new SkillActionPayload("dash:flight_wing"));
            }
            sendIfPressed(HEAL, "use:heal");
            sendIfPressed(INVISIBILITY, "use:invisibility");
            sendIfPressed(SHIELD, "use:shield");
            sendIfPressed(REWIND, "use:rewind");
            sendIfPressed(THUNDER, "use:thunder");
            if (TELEPORT.consumeClick()) {
                var target = minecraft.player.pick(50.0D, 1.0F, false);
                if (target instanceof BlockHitResult blockHit) {
                    var pos = blockHit.getBlockPos();
                    ClientPacketDistributor.sendToServer(new SkillActionPayload(
                        "teleport:" + pos.getX() + "," + pos.getY() + "," + pos.getZ()));
                } else {
                    minecraft.player.displayClientMessage(
                        net.minecraft.network.chat.Component.literal("传送：请瞄准 50×50 范围内可见的方块"), true);
                }
            }
            if (SETTINGS.consumeClick()) {
                minecraft.gui.setScreen(new SkillSettingsScreen());
            }
        }

        FlightInputPayload input = minecraft.gui.screen() == null
            ? new FlightInputPayload(
                minecraft.options.keyJump.isDown(),
                minecraft.options.keyUp.isDown(),
                minecraft.options.keyDown.isDown(),
                minecraft.options.keyLeft.isDown(),
                minecraft.options.keyRight.isDown()
            )
            : new FlightInputPayload(false, false, false, false, false);
        if (!input.equals(lastFlightInput)) {
            ClientPacketDistributor.sendToServer(input);
            lastFlightInput = input;
        }
    }

    private static void sendIfPressed(KeyMapping mapping, String action) {
        while (mapping.consumeClick()) {
            ClientPacketDistributor.sendToServer(new SkillActionPayload(action));
        }
    }
}
