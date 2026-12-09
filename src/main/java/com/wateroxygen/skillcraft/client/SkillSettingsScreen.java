package com.wateroxygen.skillcraft.client;

import com.wateroxygen.skillcraft.network.SkillActionPayload;
import com.wateroxygen.skillcraft.skill.SkillType;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Small in-game skill enable/disable panel. */
public final class SkillSettingsScreen extends Screen {
    public SkillSettingsScreen() {
        super(Component.literal("SkillCraft - Skills"));
    }

    @Override
    protected void init() {
        int buttonWidth = 220;
        int left = (this.width - buttonWidth) / 2;
        int top = Math.max(8, (this.height - 312) / 2);
        addRenderableWidget(Button.builder(
            Component.literal("Switch Balance / Overpowered Mode"),
            button -> ClientPacketDistributor.sendToServer(new SkillActionPayload("mode:toggle"))
        ).bounds(left, top, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(
            Component.literal("Toggle No Cooldown Mode"),
            button -> ClientPacketDistributor.sendToServer(new SkillActionPayload("cooldown:toggle"))
        ).bounds(left, top + 22, buttonWidth, 18).build());
        addRenderableWidget(Button.builder(
            Component.literal("Switch Dodge Variant (Active / Passive)"),
            button -> ClientPacketDistributor.sendToServer(new SkillActionPayload("dodge:variant"))
        ).bounds(left, top + 44, buttonWidth, 18).build());
        addRenderableWidget(Button.builder(
            Component.literal("Toggle Thunder Friendly Fire (OFF by default)"),
            button -> ClientPacketDistributor.sendToServer(new SkillActionPayload("thunder:friendly_fire"))
        ).bounds(left, top + 66, buttonWidth, 18).build());
        int row = 4;
        for (SkillType skill : SkillType.values()) {
            final String id = skill.id();
            addRenderableWidget(Button.builder(
                Component.literal("Toggle: " + id),
                button -> ClientPacketDistributor.sendToServer(new SkillActionPayload("toggle:" + id))
            ).bounds(left, top + row * 22, buttonWidth, 18).build());
            row++;
        }
        addRenderableWidget(Button.builder(
            Component.literal("Done"),
            button -> onClose()
        ).bounds(left, top + row * 22 + 4, buttonWidth, 18).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 12, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.gui.popScreenLayer();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
