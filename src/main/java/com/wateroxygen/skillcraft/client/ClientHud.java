package com.wateroxygen.skillcraft.client;

import com.wateroxygen.skillcraft.network.SkillHudPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Receives the authoritative skill status and draws the compact HUD. */
@EventBusSubscriber(modid = "skillcraft", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientHud {
    private static String status = "SkillCraft";

    private ClientHud() {}

    @SubscribeEvent
    public static void register(RegisterClientPayloadHandlersEvent event) {
        event.register(SkillHudPayload.TYPE, ClientHud::handle);
        NeoForge.EVENT_BUS.addListener(ClientHud::render);
    }

    private static void handle(SkillHudPayload payload, IPayloadContext context) {
        status = payload.status();
    }

    private static void render(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui) return;

        GuiGraphicsExtractor graphics = event.getGuiGraphics();
        int width = Math.min(graphics.guiWidth() - 12, minecraft.font.width(status) + 10);
        graphics.fill(6, 6, 6 + width, 23, 0x99000000);
        graphics.text(minecraft.font, status, 11, 10, 0xFFFFFF, true);
    }
}
