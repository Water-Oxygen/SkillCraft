package com.wateroxygen.skillcraft;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.wateroxygen.skillcraft.skill.SkillRuntime;
import com.wateroxygen.skillcraft.skill.SkillCommands;
import com.wateroxygen.skillcraft.network.SkillNetwork;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Main entry point for SkillCraft.
 */
@Mod(SkillCraft.MOD_ID)
public final class SkillCraft {
    public static final String MOD_ID = "skillcraft";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SkillCraft(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(SkillNetwork::register);
        NeoForge.EVENT_BUS.addListener(SkillCommands::register);
        NeoForge.EVENT_BUS.addListener(this::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(this::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(this::onDamagePost);
        NeoForge.EVENT_BUS.addListener(this::onLivingDeath);
        LOGGER.info("SkillCraft {} initialized", "0.1.0");
    }

    private void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity().level().isClientSide()) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillRuntime.tick(player);
        }
    }

    private void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && SkillRuntime.isDodging(player)) {
            event.setCanceled(true);
        }
    }

    private void onDamagePost(LivingDamageEvent.Post event) {
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            SkillRuntime.onPlayerAttack(attacker);
        }
    }

    private void onLivingDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
                && !(event.getEntity() instanceof ServerPlayer)) {
            SkillRuntime.onMobKilled(attacker);
        }
    }
}
