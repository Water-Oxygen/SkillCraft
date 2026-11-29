package com.wateroxygen.skillcraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Compact server-authoritative HUD status string. */
public record SkillHudPayload(String status) implements CustomPacketPayload {
    public static final Type<SkillHudPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath("skillcraft", "skill_hud"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SkillHudPayload> STREAM_CODEC =
        StreamCodec.composite(ByteBufCodecs.STRING_UTF8, SkillHudPayload::status, SkillHudPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
