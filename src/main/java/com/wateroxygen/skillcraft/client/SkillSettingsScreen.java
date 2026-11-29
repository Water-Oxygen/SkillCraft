package com.wateroxygen.skillcraft.client;

import com.wateroxygen.skillcraft.network.SkillActionPayload;
import com.wateroxygen.skillcraft.skill.SkillType;

import net.minecraft.client.gui.GuiGraphics;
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
        int buttonWidth = 190;
        int left = (this.width - buttonWidth) / 2;
        int top = Math.max(28, (this.height - 190) / 2);
        int row = 0;
        for (SkillType skill : SkillType.values()) {
            final String id = skill.id();
            addRenderableWidget(Button.builder(
                Component.literal("Toggle: " + id),
                button -> PacketDistributor.sendToServer(new SkillActionPayload("toggle:" + id))
            ).bounds(left, top + row * 25, buttonWidth, 20).build());
            row++;
        }
        addRenderableWidget(Button.builder(
            Component.literal("Done"),
            button -> onClose()
        ).bounds(left, top + row * 25 + 5, buttonWidth, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
