package com.wateroxygen.skillcraft;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.wateroxygen.skillcraft.skill.SkillRuntime;
import com.wateroxygen.skillcraft.skill.SkillCommands;
import com.wateroxygen.skillcraft.network.SkillNetwork;
import com.wateroxygen.skillcraft.item.SkillItems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Main entry point for SkillCraft.
 */
@Mod(SkillCraft.MOD_ID)
public final class SkillCraft {
    public static final String MOD_ID = "skillcraft";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SkillCraft(IEventBus modEventBus, ModContainer modContainer) {
        SkillItems.ITEMS.register(modEventBus);
        modEventBus.addListener(SkillNetwork::register);
        NeoForge.EVENT_BUS.addListener(SkillCommands::register);
        NeoForge.EVENT_BUS.addListener(this::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(this::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(this::onDamagePost);
        NeoForge.EVENT_BUS.addListener(this::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(this::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(this::onItemToss);
        LOGGER.info("SkillCraft {} initialized", "0.1.0");
    }

    private void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity().level().isClientSide()) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillRuntime.tick(player);
        }
    }

    private void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // 回溯无敌帧优先于闪避：无敌期间不应消耗闪避能量，也不必重复触发闪避判定。
            if (SkillRuntime.hasAutoRewindInvulnerability(player)) {
                event.setCanceled(true);
                return;
            }
            SkillRuntime.recordIncomingDamage(player);
            if (SkillRuntime.tryDodgeBlock(player, event.getAmount(),
                    isVoidDamage(event.getSource()))) {
                event.setCanceled(true);
                return;
            }
            if (SkillRuntime.tryAutoSave(player, event.getAmount())) {
                event.setCanceled(true);
            }
        }
    }

    /**
     * Void damage is excluded from dodge/auto-save. Newer Minecraft versions renamed the
     * message id from "outOfWorld" to "out_of_world"; accept both so the guard never silently
     * stops working after a version bump.
     */
    private static boolean isVoidDamage(net.minecraft.world.damagesource.DamageSource source) {
        String id = source.getMsgId();
        return "outOfWorld".equals(id) || "out_of_world".equals(id);
    }

    /**
     * Resolves the player responsible for a damage source. Depending on the Minecraft
     * version, {@code getEntity()} may return the attacker directly or the projectile that
     * delivered the hit, so fall back to the projectile's owner when needed.
     */
    private static ServerPlayer resolvePlayerAttacker(net.minecraft.world.damagesource.DamageSource source) {
        net.minecraft.world.entity.Entity entity = source.getEntity();
        if (entity instanceof ServerPlayer player) return player;
        if (entity instanceof net.minecraft.world.entity.projectile.Projectile projectile
                && projectile.getOwner() instanceof ServerPlayer owner) {
            return owner;
        }
        return null;
    }

    private void onDamagePost(LivingDamageEvent.Post event) {
        ServerPlayer attacker = resolvePlayerAttacker(event.getSource());
        if (attacker != null) {
            SkillRuntime.onPlayerAttack(attacker);
        }
    }

    private void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillRuntime.ensureFlightWing(player);
        }
    }

    private void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillRuntime.onPlayerRespawn(player);
            SkillRuntime.ensureFlightWing(player);
        }
    }

    private void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillRuntime.onPlayerLogout(player);
        }
    }

    private void onItemToss(ItemTossEvent event) {
        if (event.getEntity().getItem().is(SkillItems.FLIGHT_WING)) {
            ItemStack returned = event.getEntity().getItem().copy();
            event.setCanceled(true);
            event.getPlayer().getInventory().add(returned);
        }
    }

    private void onLivingDeath(LivingDeathEvent event) {
        ServerPlayer attacker = resolvePlayerAttacker(event.getSource());
        if (attacker != null && !(event.getEntity() instanceof ServerPlayer)) {
            SkillRuntime.onMobKilled(attacker);
        }
    }
}
