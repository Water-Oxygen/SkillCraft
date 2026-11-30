package com.wateroxygen.skillcraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Small allow-listed skill action sent from client key mappings to server. */
public record SkillActionPayload(String action) implements CustomPacketPayload {
    public static final Type<SkillActionPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath("skillcraft", "skill_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SkillActionPayload> STREAM_CODEC =
        StreamCodec.composite(ByteBufCodecs.STRING_UTF8, SkillActionPayload::action, SkillActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
