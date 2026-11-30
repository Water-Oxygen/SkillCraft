package com.wateroxygen.skillcraft.skill;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.wateroxygen.skillcraft.item.SkillItems;
import com.wateroxygen.skillcraft.network.SkillHudPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.phys.Vec3;

/**
 * Server-authoritative ability execution. The owning player data is keyed by
 * UUID so reconnects and dimension changes do not create duplicate state.
 */
public final class SkillRuntime {
    private static final Map<UUID, PlayerSkillData> DATA = new HashMap<>();
    private static final Map<UUID, TimedState> TIMED = new HashMap<>();

    private SkillRuntime() {}

    private static PlayerSkillData data(ServerPlayer player) {
        return DATA.computeIfAbsent(player.getUUID(), ignored -> {
            PlayerSkillData loaded = new PlayerSkillData();
            CompoundTag saved = player.getPersistentData().getCompoundOrEmpty("skillcraft");
            loaded.load(saved);
            return loaded;
        });
    }

    private static TimedState timed(ServerPlayer player) {
        return TIMED.computeIfAbsent(player.getUUID(), ignored -> new TimedState());
    }

    public static boolean isEnabled(ServerPlayer player, SkillType skill) {
        return data(player).isEnabled(skill);
    }

    public static void setEnabled(ServerPlayer player, SkillType skill, boolean enabled) {
        data(player).setEnabled(skill, enabled);
        if (!enabled && skill == SkillType.INVISIBILITY) {
            clearInvisibility(player);
        }
        if (skill == SkillType.FLIGHT_WING) {
            if (!enabled) {
                timed(player).flightActive = false;
                removeFlightWing(player);
            } else {
                ensureFlightWing(player);
            }
        }
    }

    public static void ensureFlightWing(ServerPlayer player) {
        if (!isEnabled(player, SkillType.FLIGHT_WING)) return;
        if (player.getOffhandItem().is(SkillItems.FLIGHT_WING)) return;
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (stack.is(SkillItems.FLIGHT_WING)) return;
        }
        player.getInventory().add(new ItemStack(SkillItems.FLIGHT_WING.get()));
    }

    private static void removeFlightWing(ServerPlayer player) {
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (stack.is(SkillItems.FLIGHT_WING)) stack.setCount(0);
        }
        if (player.getOffhandItem().is(SkillItems.FLIGHT_WING)) {
            player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
    }

    public static int remainingCooldown(ServerPlayer player, SkillType skill) {
        return data(player).remainingCooldownTicks(skill, player.level().getGameTime());
    }

    public static boolean activate(ServerPlayer player, SkillType skill) {
        long now = player.level().getGameTime();
        PlayerSkillData data = data(player);
        TimedState state = timed(player);
        // Rewind is a two-step ability: its second activation restores the marker
        // even though the post-restore cooldown has already been started.
        if (skill == SkillType.REWIND && state.rewindSnapshot != null) {
            if (now > state.rewindUntil) {
                state.rewindSnapshot = null;
                state.rewindUntil = 0L;
                return false;
            }
            state.rewindSnapshot.restore(player);
            state.rewindSnapshot = null;
            state.rewindUntil = 0L;
            return data.beginCooldown(skill, now);
        }
        if (!data.canActivate(skill, now)) return false;

        switch (skill) {
            case DODGE -> {
                if (!data.beginCooldown(skill, now)) return false;
                Vec3 look = player.getLookAngle();
                Vec3 impulse = new Vec3(-look.x, 0.18, -look.z).normalize().scale(1.05);
                player.setDeltaMovement(player.getDeltaMovement().add(impulse));
                state.dodgeUntil = now + 30L;
            }
            case HEAL -> {
                if (!data.beginCooldown(skill, now)) return false;
                player.heal(10.0F);
            }
            case INVISIBILITY -> {
                if (!data.beginCooldown(skill, now)) return false;
                state.invisibilityUntil = now + 200L;
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200, 0, false, false, true));
                AttributeInstance movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
                if (movement != null) {
                    movement.addOrUpdateTransientModifier(new AttributeModifier(
                        Identifier.fromNamespaceAndPath("skillcraft", "invisibility_speed"),
                        0.25,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
                    ));
                }
            }
            case SHIELD -> {
                if (!data.beginCooldown(skill, now)) return false;
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 600, 3, false, true, true));
            }
            case REWIND -> {
                state.rewindSnapshot = RewindSnapshot.capture(player);
                state.rewindUntil = now + 600L;
            }
            case FLIGHT_WING -> {
                if (state.flightActive) {
                    stopFlight(player, state);
                } else if (!startFlight(player, state)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean startFlight(ServerPlayer player, TimedState state) {
        if (!isEnabled(player, SkillType.FLIGHT_WING) || !data(player).hasFlightEnergy()) return false;
        ItemStack currentOffhand = player.getOffhandItem();
        state.stowedOffhand = ItemStack.EMPTY;
        state.stowedOffhandSlot = -1;
        state.stowedInMainHand = false;

        if (!currentOffhand.isEmpty()) {
            List<ItemStack> inventory = player.getInventory().getNonEquipmentItems();
            int emptySlot = -1;
            for (int i = 0; i < inventory.size(); i++) {
                if (inventory.get(i).isEmpty()) {
                    emptySlot = i;
                    break;
                }
            }
            if (emptySlot >= 0) {
                state.stowedOffhand = currentOffhand.copy();
                state.stowedOffhandSlot = emptySlot;
                player.getInventory().setItem(emptySlot, state.stowedOffhand.copy());
                player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            } else if (player.getMainHandItem().isEmpty()) {
                state.stowedOffhand = currentOffhand.copy();
                state.stowedInMainHand = true;
                player.setItemSlot(EquipmentSlot.MAINHAND, state.stowedOffhand.copy());
                player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            } else {
                return false;
            }
        }

        player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(SkillItems.FLIGHT_WING.get()));
        state.flightActive = true;
        state.flightJump = false;
        state.flightForward = false;
        state.flightBackward = false;
        state.flightLeft = false;
        state.flightRight = false;
        state.dashTicks = 0;
        return true;
    }

    private static void stopFlight(ServerPlayer player, TimedState state) {
        state.flightActive = false;
        state.flightJump = false;
        state.flightForward = false;
        state.flightBackward = false;
        state.flightLeft = false;
        state.flightRight = false;
        state.dashTicks = 0;

        if (player.getOffhandItem().is(SkillItems.FLIGHT_WING)) {
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        if (!state.stowedOffhand.isEmpty()) {
            ItemStack restore = state.stowedOffhand.copy();
            if (state.stowedOffhandSlot >= 0) {
                ItemStack slotStack = player.getInventory().getItem(state.stowedOffhandSlot);
                if (ItemStack.isSameItemSameComponents(slotStack, restore)) {
                    player.getInventory().setItem(state.stowedOffhandSlot, ItemStack.EMPTY);
                } else if (!player.getInventory().add(restore.copy())) {
                    player.setItemSlot(EquipmentSlot.OFFHAND, restore);
                    clearStowed(state);
                    return;
                }
            } else if (state.stowedInMainHand) {
                ItemStack main = player.getMainHandItem();
                if (ItemStack.isSameItemSameComponents(main, restore)) {
                    player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                } else if (!player.getInventory().add(restore.copy())) {
                    player.setItemSlot(EquipmentSlot.OFFHAND, restore);
                    clearStowed(state);
                    return;
                }
            }
            player.setItemSlot(EquipmentSlot.OFFHAND, restore);
        }
        clearStowed(state);
    }

    private static void clearStowed(TimedState state) {
        state.stowedOffhand = ItemStack.EMPTY;
        state.stowedOffhandSlot = -1;
        state.stowedInMainHand = false;
    }

    public static boolean dashFlight(ServerPlayer player) {
        TimedState state = timed(player);
        if (!isFlightActive(player) || state.dashTicks > 0) return false;
        if (!data(player).consumeFlightEnergy(5.0F, player.level().getGameTime())) return false;
        state.dashVelocity = player.getLookAngle().normalize().scale(1.4);
        state.dashTicks = 13;
        return true;
    }

    public static boolean isDodging(ServerPlayer player) {
        return timed(player).dodgeUntil > player.level().getGameTime();
    }

    public static boolean isFlightActive(ServerPlayer player) {
        return timed(player).flightActive && data(player).isEnabled(SkillType.FLIGHT_WING);
    }

    public static float flightEnergy(ServerPlayer player) {
        return data(player).flightEnergy();
    }

    public static void setFlightInput(ServerPlayer player, boolean jump, boolean forward, boolean backward, boolean left, boolean right) {
        TimedState state = timed(player);
        if (!isFlightActive(player)) {
            state.flightJump = false;
            state.flightForward = false;
            state.flightBackward = false;
            state.flightLeft = false;
            state.flightRight = false;
            return;
        }
        state.flightJump = jump;
        state.flightForward = forward;
        state.flightBackward = backward;
        state.flightLeft = left;
        state.flightRight = right;
    }

    public static void tick(ServerPlayer player) {
        long now = player.level().getGameTime();
        TimedState state = timed(player);
        PlayerSkillData data = data(player);

        if (state.invisibilityUntil > 0 && now >= state.invisibilityUntil) {
            clearInvisibility(player);
            state.invisibilityUntil = 0;
        }
        if (state.rewindSnapshot != null && now >= state.rewindUntil) {
            state.rewindSnapshot = null;
            state.rewindUntil = 0;
        }

        boolean hasFlightInput = state.flightJump || state.flightForward || state.flightBackward
            || state.flightLeft || state.flightRight;
        boolean poweredFlight = isFlightActive(player) && data.hasFlightEnergy();
        data.tickFlightEnergy(now, poweredFlight);
        if (isFlightActive(player) && !data.hasFlightEnergy()) {
            stopFlight(player, state);
        }
        if (state.dashTicks > 0 && isFlightActive(player)) {
            player.setDeltaMovement(state.dashVelocity);
            state.dashTicks--;
        } else if (isFlightActive(player) && data.hasFlightEnergy()) {
            float yaw = player.getYRot() * ((float) Math.PI / 180.0F);
            Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
            Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
            Vec3 input = Vec3.ZERO;
            if (state.flightForward) input = input.add(forward);
            if (state.flightBackward) input = input.subtract(forward);
            if (state.flightRight) input = input.add(right);
            if (state.flightLeft) input = input.subtract(right);
            if (input.lengthSqr() > 1.0E-5) input = input.normalize().scale(0.18);

            Vec3 velocity = player.getDeltaMovement();
            Vec3 horizontal = new Vec3(velocity.x * 0.82 + input.x, 0.0, velocity.z * 0.82 + input.z);
            double maxHorizontal = 0.62; // approximately 2.2x sprint movement
            if (horizontal.length() > maxHorizontal) horizontal = horizontal.normalize().scale(maxHorizontal);
            // WASD remains available during descent; only holding jump applies lift.
            double vertical = state.flightJump ? Math.min(0.18, velocity.y + 0.12) : velocity.y;
            player.setDeltaMovement(horizontal.x, vertical, horizontal.z);
            if (state.flightJump && player.level() instanceof ServerLevel serverLevel && now % 2L == 0L) {
                serverLevel.sendParticles(ParticleTypes.DAMAGE_INDICATOR,
                    player.getX(), player.getY() + 0.15, player.getZ(),
                    3, 0.22, 0.08, 0.22, 0.01);
            }
        }

        // Store settings, cooldown deadlines, and energy on the player itself.
        player.getPersistentData().put("skillcraft", data.save());
        if (now % 5L == 0L) {
            PacketDistributor.sendToPlayer(player, new SkillHudPayload(buildHudStatus(player, data, now)));
        }
    }

    private static String buildHudStatus(ServerPlayer player, PlayerSkillData data, long now) {
        StringBuilder text = new StringBuilder("SkillCraft  ");
        for (SkillType skill : SkillType.values()) {
            int remaining = data.remainingCooldownTicks(skill, now);
            if (remaining > 0) {
                text.append(skill.id()).append(' ').append((remaining + 19) / 20).append("s  ");
            }
        }
        text.append("Wing ").append(Math.round(data.flightEnergy() * 10.0F) / 10.0F).append("/8");
        if (isFlightActive(player)) text.append("  ACTIVE");
        return text.toString();
    }

    public static void onPlayerAttack(ServerPlayer player) {
        TimedState state = timed(player);
        if (state.invisibilityUntil > 0 || player.hasEffect(MobEffects.INVISIBILITY)) {
            clearInvisibility(player);
            state.invisibilityUntil = 0;
        }
    }

    public static void onMobKilled(ServerPlayer player) {
        data(player).halveRemainingCooldown(SkillType.INVISIBILITY, player.level().getGameTime());
    }

    private static void clearInvisibility(ServerPlayer player) {
        player.removeEffect(MobEffects.INVISIBILITY);
        AttributeInstance movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement != null) {
            movement.removeModifier(Identifier.fromNamespaceAndPath("skillcraft", "invisibility_speed"));
        }
    }

    private static final class TimedState {
        long dodgeUntil;
        long invisibilityUntil;
        long rewindUntil;
        boolean flightActive;
        boolean flightJump;
        boolean flightForward;
        boolean flightBackward;
        boolean flightLeft;
        boolean flightRight;
        ItemStack stowedOffhand = ItemStack.EMPTY;
        int stowedOffhandSlot = -1;
        boolean stowedInMainHand;
        int dashTicks;
        Vec3 dashVelocity = Vec3.ZERO;
        RewindSnapshot rewindSnapshot;
    }

    private record RewindSnapshot(float health, List<MobEffectInstance> effects) {
        static RewindSnapshot capture(ServerPlayer player) {
            Collection<MobEffectInstance> active = player.getActiveEffects();
            List<MobEffectInstance> copy = new ArrayList<>(active.size());
            for (MobEffectInstance effect : active) copy.add(new MobEffectInstance(effect));
            return new RewindSnapshot(player.getHealth(), copy);
        }

        void restore(ServerPlayer player) {
            player.setHealth(Math.min(health, player.getMaxHealth()));
            player.removeAllEffects();
            for (MobEffectInstance effect : effects) {
                player.addEffect(new MobEffectInstance(effect));
            }
        }
    }
}
