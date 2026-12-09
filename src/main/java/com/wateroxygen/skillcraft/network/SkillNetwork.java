package com.wateroxygen.skillcraft.network;

import com.wateroxygen.skillcraft.skill.SkillRuntime;
import com.wateroxygen.skillcraft.skill.SkillType;
import net.minecraft.core.BlockPos;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Registers and validates all client-to-server gameplay inputs. */
public final class SkillNetwork {
    private SkillNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(SkillActionPayload.TYPE, SkillActionPayload.STREAM_CODEC, SkillNetwork::handleAction);
        registrar.playToServer(FlightInputPayload.TYPE, FlightInputPayload.STREAM_CODEC, SkillNetwork::handleFlightInput);
        registrar.playToClient(SkillHudPayload.TYPE, SkillHudPayload.STREAM_CODEC);
    }

    private static void handleAction(SkillActionPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        String[] parts = payload.action().split(":", 2);
        if (parts.length != 2) return;
        if (parts[0].equals("cooldown")) {
            if (parts[1].equals("toggle")) SkillRuntime.toggleNoCooldown(player);
            return;
        }
        if (parts[0].equals("dodge") && parts[1].equals("variant")) {
            SkillRuntime.toggleDodgeVariant(player);
            return;
        }
        if (parts[0].equals("thunder") && parts[1].equals("friendly_fire")) {
            SkillRuntime.toggleThunderFriendlyFire(player);
            return;
        }
        if (parts[0].equals("teleport")) {
            String[] coordinates = parts[1].split(",", 3);
            if (coordinates.length != 3) return;
            try {
                BlockPos target = new BlockPos(Integer.parseInt(coordinates[0]),
                    Integer.parseInt(coordinates[1]), Integer.parseInt(coordinates[2]));
                SkillRuntime.beginTeleport(player, target);
            } catch (NumberFormatException ignored) {
                // Malformed client coordinates are ignored; server validates range and safety.
            }
            return;
        }
        if (parts[0].equals("mode")) {
            if (parts[1].equals("toggle")) {
                SkillRuntime.setSkillMode(player,
                    SkillRuntime.skillMode(player) == com.wateroxygen.skillcraft.skill.SkillMode.BALANCED
                        ? "overpowered" : "balanced");
            }
            return;
        }
        final SkillType skill;
        try {
            skill = SkillType.byId(parts[1]);
        } catch (IllegalArgumentException ignored) {
            return;
        }
        switch (parts[0]) {
            case "use" -> SkillRuntime.activate(player, skill);
            case "toggle" -> SkillRuntime.setEnabled(player, skill, !SkillRuntime.isEnabled(player, skill));
            case "dash" -> {
                if (skill == SkillType.FLIGHT_WING) SkillRuntime.dashFlight(player);
            }
            default -> {
                // Unknown client actions are ignored.
            }
        }
    }

    private static void handleFlightInput(FlightInputPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            SkillRuntime.setFlightInput(player, payload.jump(), payload.forward(), payload.backward(), payload.left(), payload.right());
        }
    }
}
