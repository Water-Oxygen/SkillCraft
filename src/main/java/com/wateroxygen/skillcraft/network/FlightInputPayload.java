package com.wateroxygen.skillcraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client input state for the server-authoritative jet-assisted flight. */
public record FlightInputPayload(boolean jump, boolean forward, boolean backward, boolean left, boolean right)
        implements CustomPacketPayload {
    public static final Type<FlightInputPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath("skillcraft", "flight_input"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FlightInputPayload> STREAM_CODEC =
        StreamCodec.composite(
            ByteBufCodecs.BOOL, FlightInputPayload::jump,
            ByteBufCodecs.BOOL, FlightInputPayload::forward,
            ByteBufCodecs.BOOL, FlightInputPayload::backward,
            ByteBufCodecs.BOOL, FlightInputPayload::left,
            ByteBufCodecs.BOOL, FlightInputPayload::right,
            FlightInputPayload::new
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
