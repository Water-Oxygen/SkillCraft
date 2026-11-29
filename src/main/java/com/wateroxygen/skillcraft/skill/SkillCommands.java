package com.wateroxygen.skillcraft.skill;

import com.mojang.brigadier.arguments.StringArgumentType;

import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Temporary server command interface for testing abilities before the
 * configurable client keybind and skill-selection screen are added.
 */
public final class SkillCommands {
    private SkillCommands() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("skillcraft")
            .then(Commands.literal("use")
                .then(Commands.argument("skill", StringArgumentType.word())
                    .executes(context -> {
                        if (!(context.getSource().getEntity() instanceof ServerPlayer player)) return 0;
                        SkillType skill = parseSkill(context.getSource(), StringArgumentType.getString(context, "skill"));
                        if (skill == null) return 0;
                        boolean activated = SkillRuntime.activate(player, skill);
                        context.getSource().sendSuccess(
                            () -> Component.literal(activated
                                ? "SkillCraft: activated " + skill.id()
                                : "SkillCraft: unavailable, disabled, or on cooldown: " + skill.id()),
                            false
                        );
                        return activated ? 1 : 0;
                    })))
            .then(Commands.literal("toggle")
                .then(Commands.argument("skill", StringArgumentType.word())
                    .executes(context -> {
                        if (!(context.getSource().getEntity() instanceof ServerPlayer player)) return 0;
                        SkillType skill = parseSkill(context.getSource(), StringArgumentType.getString(context, "skill"));
                        if (skill == null) return 0;
                        boolean enabled = !SkillRuntime.isEnabled(player, skill);
                        SkillRuntime.setEnabled(player, skill, enabled);
                        context.getSource().sendSuccess(
                            () -> Component.literal("SkillCraft: " + skill.id() + " " + (enabled ? "enabled" : "disabled")),
                            false
                        );
                        return 1;
                    })))
        );
    }

    private static SkillType parseSkill(net.minecraft.commands.CommandSourceStack source, String id) {
        try {
            return SkillType.byId(id);
        } catch (IllegalArgumentException exception) {
            source.sendFailure(Component.literal("Unknown skill. Use: dodge, flight_wing, heal, invisibility, shield, rewind"));
            return null;
        }
    }
}
