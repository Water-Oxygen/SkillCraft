package com.wateroxygen.skillcraft.skill;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;

import com.wateroxygen.skillcraft.item.SkillItems;
import com.wateroxygen.skillcraft.network.SkillHudPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.NameAndId;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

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

    public static SkillMode skillMode(ServerPlayer player) {
        return data(player).skillMode();
    }

    public static void setSkillMode(ServerPlayer player, String modeId) {
        try {
            data(player).setSkillMode(SkillMode.byId(modeId));
            player.getPersistentData().put("skillcraft", data(player).save());
            String label = data(player).skillMode() == SkillMode.BALANCED ? "平衡版" : "超标版";
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("SkillCraft：已切换为" + label));
        } catch (IllegalArgumentException ignored) {
            // Ignore unsupported mode identifiers from clients.
        }
    }

    public static boolean noCooldown(ServerPlayer player) {
        return data(player).noCooldown();
    }

    public static boolean thunderFriendlyFire(ServerPlayer player) {
        return data(player).thunderFriendlyFire();
    }

    public static void toggleThunderFriendlyFire(ServerPlayer player) {
        PlayerSkillData playerData = data(player);
        playerData.setThunderFriendlyFire(!playerData.thunderFriendlyFire());
        player.getPersistentData().put("skillcraft", playerData.save());
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
            "SkillCraft：雷罚友军伤害已" + (playerData.thunderFriendlyFire() ? "开启" : "关闭")));
    }

    public static void toggleNoCooldown(ServerPlayer player) {
        PlayerSkillData playerData = data(player);
        if (!playerData.noCooldown() && !player.level().getServer().getPlayerList().isOp(player.nameAndId())) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "SkillCraft：无冷却模式仅能在开启作弊或拥有管理员权限的世界中使用"));
            return;
        }
        playerData.setNoCooldown(!playerData.noCooldown());
        player.getPersistentData().put("skillcraft", playerData.save());
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
            "SkillCraft：无冷却模式已" + (playerData.noCooldown() ? "开启" : "关闭")
            + "（飞行能量锁定为 999）"));
    }

    private static boolean isBalanced(ServerPlayer player) {
        return skillMode(player) == SkillMode.BALANCED;
    }

    private static int cooldownTicks(ServerPlayer player, SkillType skill) {
        if (!isBalanced(player)) return skill.cooldownTicks();
        return switch (skill) {
            case DODGE -> 300;       // 15 seconds
            case HEAL -> 500;        // 25 seconds
            case INVISIBILITY -> 600;// 30 seconds
            case SHIELD -> 800;      // 40 seconds
            case REWIND -> 1200;     // 60 seconds
            case FLIGHT_WING -> 0;
            case THUNDER -> 2400;
            case TELEPORT -> 1900;
        };
    }

    private static boolean beginSkillCooldown(ServerPlayer player, SkillType skill, long now) {
        return data(player).beginCooldownTicks(skill, now, cooldownTicks(player, skill));
    }

    private static boolean beginAutomaticCooldown(ServerPlayer player, SkillType skill, long now) {
        return data(player).beginCooldownTicks(skill, now, cooldownTicks(player, skill) * 2);
    }

    public static void setEnabled(ServerPlayer player, SkillType skill, boolean enabled) {
        data(player).setEnabled(skill, enabled);
        TimedState state = timed(player);
        if (!enabled) {
            if (skill == SkillType.DODGE) {
                state.dodgeUntil = 0L;
                state.dodgeBlocksRemaining = 0;
            } else if (skill == SkillType.INVISIBILITY) {
                if (SkillInvisibilityRules.isActive(state.invisibilityUntil, player.level().getGameTime())) {
                    clearInvisibility(player, state);
                    state.invisibilityUntil = 0L;
                }
            } else if (skill == SkillType.REWIND) {
                state.rewindSnapshot = null;
                state.rewindUntil = 0L;
            } else if (skill == SkillType.THUNDER) {
                clearThunderZone(state);
            } else if (skill == SkillType.TELEPORT) {
                state.teleportCastUntil = 0L;
                state.teleportRecoveryUntil = 0L;
                state.teleportTarget = null;
            }
        }
        if (skill == SkillType.FLIGHT_WING) {
            if (!enabled) {
                stopFlight(player, state);
                removeFlightWing(player);
            } else {
                ensureFlightWing(player);
            }
        }
        player.getPersistentData().put("skillcraft", data(player).save());
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
            "SkillCraft：" + skill.id() + " 已" + (enabled ? "启用" : "禁用")));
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
        if (skill == SkillType.REWIND && data.isEnabled(SkillType.REWIND) && state.rewindSnapshot != null) {
            if (now > state.rewindUntil) {
                state.rewindSnapshot = null;
                state.rewindUntil = 0L;
                return false;
            }
            state.rewindSnapshot.restore(player);
            state.rewindSnapshot = null;
            state.rewindUntil = 0L;
            return beginSkillCooldown(player, skill, now);
        }
        if (!data.canActivate(skill, now)) return false;

        switch (skill) {
            case DODGE -> {
                if (data.passiveDodge()) return false;
                int dodgeCooldown = 300;
                if (isBalanced(player) && !data.consumeDodgeEnergy(3.0F)) {
                    dodgeCooldown = 450;
                }
                if (!data.beginCooldownTicks(skill, now, dodgeCooldown)) return false;
                state.dodgeUntil = now + 30L;
                state.dodgeBlocksRemaining = 3;
            }
            case HEAL -> {
                if (!beginSkillCooldown(player, skill, now)) return false;
                player.heal(isBalanced(player) ? 6.0F : 10.0F);
            }
            case INVISIBILITY -> {
                if (!beginSkillCooldown(player, skill, now)) return false;
                int invisibilityDuration = isBalanced(player) ? 140 : 200;
                state.priorInvisibility = player.getEffect(MobEffects.INVISIBILITY) == null
                    ? null : new MobEffectInstance(player.getEffect(MobEffects.INVISIBILITY));
                state.invisibilityUntil = now + invisibilityDuration;
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, invisibilityDuration, 0, false, false, true));
                AttributeInstance movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
                if (movement != null) {
                    movement.addOrUpdateTransientModifier(new AttributeModifier(
                        Identifier.fromNamespaceAndPath("skillcraft", "invisibility_speed"),
                        isBalanced(player) ? 0.15 : 0.25,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
                    ));
                }
            }
            case SHIELD -> {
                if (!beginSkillCooldown(player, skill, now)) return false;
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION,
                    isBalanced(player) ? 300 : 600, isBalanced(player) ? 1 : 3, false, true, true));
            }
            case REWIND -> {
                state.rewindSnapshot = RewindSnapshot.capture(player);
                state.rewindUntil = now + (isBalanced(player) ? 400L : 600L);
            }
            case FLIGHT_WING -> {
                if (state.flightActive) {
                    stopFlight(player, state);
                } else if (!startFlight(player, state)) {
                    return false;
                }
            }
            case THUNDER -> {
                if (!beginSkillCooldown(player, skill, now)) return false;
                clearThunderZone(state);
                state.thunderZone = new ThunderZone(player.getX(), player.getY(), player.getZ(), now + 601L, now + 20L);
            }
            case TELEPORT -> { return false; }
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
            boolean restoreToOffhand = true;
            if (state.stowedOffhandSlot >= 0) {
                ItemStack slotStack = player.getInventory().getItem(state.stowedOffhandSlot);
                if (ItemStack.isSameItemSameComponents(slotStack, restore)) {
                    player.getInventory().setItem(state.stowedOffhandSlot, ItemStack.EMPTY);
                } else {
                    restoreToOffhand = !player.getInventory().add(restore.copy());
                }
            } else if (state.stowedInMainHand) {
                ItemStack main = player.getMainHandItem();
                if (ItemStack.isSameItemSameComponents(main, restore)) {
                    player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                } else {
                    restoreToOffhand = !player.getInventory().add(restore.copy());
                }
            }
            if (restoreToOffhand) player.setItemSlot(EquipmentSlot.OFFHAND, restore);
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
        if (!data(player).consumeFlightEnergy(isBalanced(player) ? 6.0F : 5.0F, player.level().getGameTime())) return false;
        state.dashVelocity = player.getLookAngle().normalize().scale(isBalanced(player) ? 1.1 : 1.4);
        state.dashTicks = isBalanced(player) ? 10 : 13;
        return true;
    }

    public static boolean isDodging(ServerPlayer player) {
        TimedState state = timed(player);
        return state.dodgeUntil > player.level().getGameTime() && state.dodgeBlocksRemaining > 0
            && !data(player).passiveDodge() && data(player).isEnabled(SkillType.DODGE);
    }

    /** Records every incoming hit attempt so energy regeneration pauses during combat. */
    public static void recordIncomingDamage(ServerPlayer player) {
        data(player).recordDodgeDamage(player.level().getGameTime());
    }

    /**
     * Resolves the two dodge variants before vanilla applies damage.
     * The void bypasses both variants; fall and fire are ordinary resistible damage.
     */
    public static boolean tryDodgeBlock(ServerPlayer player, float incomingDamage, boolean voidDamage) {
        if (voidDamage || !Float.isFinite(incomingDamage) || incomingDamage <= 0.0F) return false;
        PlayerSkillData playerData = data(player);
        if (!playerData.isEnabled(SkillType.DODGE)) return false;
        long now = player.level().getGameTime();

        if (playerData.passiveDodge()) {
            float availableHealth = player.getHealth() + player.getAbsorptionAmount();
            float cost = incomingDamage >= availableHealth ? 10.0F
                : incomingDamage < 4.0F ? 3.0F
                : incomingDamage < 9.0F ? 5.0F : 8.0F;
            return playerData.consumeDodgeEnergy(cost);
        }

        TimedState state = timed(player);
        if (state.dodgeUntil <= now || state.dodgeBlocksRemaining <= 0) return false;
        state.dodgeBlocksRemaining--;
        boolean highDamage = incomingDamage >= 9.0F
            || incomingDamage >= player.getHealth() + player.getAbsorptionAmount();
        playerData.reduceRemainingCooldown(SkillType.DODGE, now, highDamage ? 30 : 10);
        if (state.dodgeBlocksRemaining <= 0) state.dodgeUntil = now;
        return true;
    }

    public static void toggleDodgeVariant(ServerPlayer player) {
        PlayerSkillData playerData = data(player);
        playerData.setPassiveDodge(!playerData.passiveDodge());
        TimedState state = timed(player);
        state.dodgeUntil = 0L;
        state.dodgeBlocksRemaining = 0;
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
            "SkillCraft：闪避模式已切换为" + (playerData.passiveDodge() ? "被动（自动抵挡）" : "主动（按键触发）")));
    }

    public static boolean hasAutoRewindInvulnerability(ServerPlayer player) {
        return timed(player).autoInvulnerableUntil > player.level().getGameTime();
    }



    /**
     * Handles lethal incoming damage. Only Heal and a live Rewind marker may
     * trigger automatically; all other skills remain manual-only.
     */
    public static boolean tryAutoSave(ServerPlayer player, float incomingDamage) {
        if (!Float.isFinite(incomingDamage) || incomingDamage <= 0.0F) return false;
        if (incomingDamage < player.getHealth() + player.getAbsorptionAmount()) return false;

        long now = player.level().getGameTime();
        PlayerSkillData skillData = data(player);
        TimedState state = timed(player);

        // A marked Rewind takes priority: restore position and half the marked health, but no effects.
        if (state.rewindSnapshot != null && now <= state.rewindUntil
                && skillData.canActivate(SkillType.REWIND, now)) {
            if (!beginAutomaticCooldown(player, SkillType.REWIND, now)) return false;
            state.rewindSnapshot.restoreAuto(player);
            state.rewindSnapshot = null;
            state.rewindUntil = 0L;
            state.autoInvulnerableUntil = now + (isBalanced(player) ? 20L : 30L);
            return true;
        }

        // Automatic Heal doubles its cooldown. Balanced mode restores half; Overpowered keeps the full heal.
        if (skillData.canActivate(SkillType.HEAL, now)
                && beginAutomaticCooldown(player, SkillType.HEAL, now)) {
            // Balanced mode trades some emergency strength for the doubled cooldown.
            // Overpowered mode keeps the full normal heal; only its cooldown is extended.
            player.heal(isBalanced(player) ? 3.0F : 10.0F);
            return true;
        }
        return false;
    }

    public static boolean isFlightActive(ServerPlayer player) {
        return timed(player).flightActive && data(player).isEnabled(SkillType.FLIGHT_WING);
    }

    public static float flightEnergy(ServerPlayer player) {
        return data(player).flightEnergy();
    }

    public static void setFlightInput(ServerPlayer player, boolean jump, boolean forward, boolean backward, boolean left, boolean right) {
        TimedState state = timed(player);
        state.moveForward = forward;
        state.moveBackward = backward;
        state.moveLeft = left;
        state.moveRight = right;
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
        if (data.noCooldown() && !player.level().getServer().getPlayerList().isOp(player.nameAndId())) {
            data.setNoCooldown(false);
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "SkillCraft：当前世界未启用作弊权限，无冷却模式已自动关闭"));
        }

        if (state.dodgeStrengthUntil > 0 && now >= state.dodgeStrengthUntil) {
            state.dodgeStrengthUntil = 0L;
        }
        if (state.invisibilityUntil > 0 && now >= state.invisibilityUntil) {
            clearInvisibility(player, state);
            state.invisibilityUntil = 0;
        }
        if (state.rewindSnapshot != null && now >= state.rewindUntil) {
            state.rewindSnapshot = null;
            state.rewindUntil = 0;
        }

        data.tickDodgeEnergy(now);
        tickThunderZone(player, state, now);
        tickTeleport(player, state, now);

        boolean poweredFlight = isFlightActive(player) && data.hasFlightEnergy() && state.dashTicks <= 0;
        data.tickFlightEnergy(now, poweredFlight);
        if (isFlightActive(player) && !data.hasFlightEnergy() && state.dashTicks <= 0) {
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
            if (input.lengthSqr() > 1.0E-5) input = input.normalize().scale(isBalanced(player) ? 0.13 : 0.18);

            Vec3 velocity = player.getDeltaMovement();
            Vec3 horizontal = new Vec3(velocity.x * 0.82 + input.x, 0.0, velocity.z * 0.82 + input.z);
            double maxHorizontal = isBalanced(player) ? 0.45 : 0.62; // balanced: ~1.6x sprint; overpowered: ~2.2x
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
        StringBuilder text = new StringBuilder("SkillCraft [" + (data.skillMode() == SkillMode.BALANCED ? "BALANCED" : "OVERPOWERED") + "]"
            + (data.noCooldown() ? " [NO COOLDOWN]" : "") + "  ");
        for (SkillType skill : SkillType.values()) {
            int remaining = data.remainingCooldownTicks(skill, now);
            if (remaining > 0) {
                text.append(skill.id()).append(' ').append((remaining + 19) / 20).append("s  ");
            }
        }
        text.append("Dodge ").append(Math.round(data.dodgeEnergy() * 10.0F) / 10.0F)
            .append("/10 ").append(data.passiveDodge() ? "[PASSIVE]" : "[ACTIVE]").append("  ");
        text.append("Wing ").append(Math.round(data.flightEnergy() * 10.0F) / 10.0F)
            .append(data.noCooldown() ? "/999" : "/8");
        if (isFlightActive(player)) text.append("  ACTIVE");
        if (data.thunderFriendlyFire()) text.append("  THUNDER-FF:ON");
        return text.toString();
    }

    public static void onPlayerAttack(ServerPlayer player) {
        TimedState state = timed(player);
        if (SkillInvisibilityRules.isActive(state.invisibilityUntil, player.level().getGameTime())) {
            clearInvisibility(player, state);
            state.invisibilityUntil = 0L;
        }
        if (state.dodgeStrengthUntil > 0L) {
            player.removeEffect(MobEffects.STRENGTH);
            state.dodgeStrengthUntil = 0L;
        }
    }

    public static void onMobKilled(ServerPlayer player) {
        data(player).halveRemainingCooldown(SkillType.INVISIBILITY, player.level().getGameTime());
    }

    /** Releases transient entities and equipment state when a player disconnects. */
    public static void onPlayerLogout(ServerPlayer player) {
        TimedState state = TIMED.remove(player.getUUID());
        if (state != null) {
            if (SkillInvisibilityRules.isActive(state.invisibilityUntil, player.level().getGameTime())) {
                clearInvisibility(player, state);
                state.invisibilityUntil = 0L;
            }
            clearThunderZone(state);
            if (state.flightActive || !state.stowedOffhand.isEmpty()) stopFlight(player, state);
        }
        PlayerSkillData playerData = DATA.remove(player.getUUID());
        if (playerData != null) player.getPersistentData().put("skillcraft", playerData.save());
    }

    /** Death/respawn must not carry active casts or a field's movement modifiers into the new player entity. */
    public static void onPlayerRespawn(ServerPlayer player) {
        TimedState state = TIMED.remove(player.getUUID());
        if (state != null) {
            if (SkillInvisibilityRules.isActive(state.invisibilityUntil, player.level().getGameTime())) {
                clearInvisibility(player, state);
                state.invisibilityUntil = 0L;
            }
            clearThunderZone(state);
            if (state.flightActive || !state.stowedOffhand.isEmpty()) stopFlight(player, state);
        }
    }

    private static void clearInvisibility(ServerPlayer player, TimedState state) {
        player.removeEffect(MobEffects.INVISIBILITY);
        if (state.priorInvisibility != null && state.priorInvisibility.getDuration() > 0) {
            player.addEffect(new MobEffectInstance(state.priorInvisibility));
        }
        state.priorInvisibility = null;
        AttributeInstance movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement != null) {
            movement.removeModifier(Identifier.fromNamespaceAndPath("skillcraft", "invisibility_speed"));
        }
    }

    private static final class TimedState {
        long dodgeUntil;
        int dodgeBlocksRemaining;
        long dodgeStrengthUntil;
        long autoInvulnerableUntil;
        boolean moveForward;
        boolean moveBackward;
        boolean moveLeft;
        boolean moveRight;
        long invisibilityUntil;
        MobEffectInstance priorInvisibility;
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
        ThunderZone thunderZone;
        BlockPos teleportTarget;
        long teleportCastUntil;
        long teleportRecoveryUntil;
    }

    private static final class ThunderZone {
        final double x, y, z;
        final long endTick;
        final UUID id = UUID.randomUUID();
        final Identifier slowModifierId = Identifier.fromNamespaceAndPath("skillcraft", "thunder_slow_" + id.toString().replace("-", ""));
        final Map<UUID, LivingEntity> slowedEntities = new HashMap<>();
        long nextDamageTick;

        ThunderZone(double x, double y, double z, long endTick, long nextDamageTick) {
            this.x = x; this.y = y; this.z = z;
            this.endTick = endTick; this.nextDamageTick = nextDamageTick;
        }
    }

    private static void tickThunderZone(ServerPlayer owner, TimedState state, long now) {
        ThunderZone zone = state.thunderZone;
        if (zone == null) return;
        if (!owner.isAlive() || !data(owner).isEnabled(SkillType.THUNDER) || now >= zone.endTick
                || !(owner.level() instanceof ServerLevel level)) {
            clearThunderZone(state);
            return;
        }
        AABB area = new AABB(zone.x - 7.5, zone.y - 4.0, zone.z - 7.5,
            zone.x + 7.5, zone.y + 4.0, zone.z + 7.5);
        if (now % 4L == 0L) {
            for (int offset = -7; offset <= 7; offset += 2) {
                level.sendParticles(ParticleTypes.END_ROD, zone.x + offset, zone.y + 0.15, zone.z - 7.5,
                    1, 0.08, 0.04, 0.08, 0.01);
                level.sendParticles(ParticleTypes.END_ROD, zone.x + offset, zone.y + 0.15, zone.z + 7.5,
                    1, 0.08, 0.04, 0.08, 0.01);
                level.sendParticles(ParticleTypes.END_ROD, zone.x - 7.5, zone.y + 0.15, zone.z + offset,
                    1, 0.08, 0.04, 0.08, 0.01);
                level.sendParticles(ParticleTypes.END_ROD, zone.x + 7.5, zone.y + 0.15, zone.z + offset,
                    1, 0.08, 0.04, 0.08, 0.01);
            }
        }
        Set<UUID> inside = new HashSet<>();
        boolean damageTick = now >= zone.nextDamageTick;
        boolean friendlyFire = data(owner).thunderFriendlyFire();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (target instanceof ServerPlayer playerTarget) {
                playerTarget.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 2, 2, false, false, true));
                playerTarget.addEffect(new MobEffectInstance(MobEffects.SPEED, 2, 2, false, false, true));
                playerTarget.addEffect(new MobEffectInstance(MobEffects.HASTE, 2, 2, false, false, true));
                playerTarget.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 2, 1, false, false, true));
                continue;
            }
            // Friendly-fire off: spare pets, mounts, passive animals and villagers.
            if (!friendlyFire && isFriendlyMob(target)) continue;
            inside.add(target.getUUID());
            zone.slowedEntities.put(target.getUUID(), target);
            AttributeInstance movement = target.getAttribute(Attributes.MOVEMENT_SPEED);
            if (movement != null) {
                movement.addOrUpdateTransientModifier(new AttributeModifier(
                    zone.slowModifierId, -0.80, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 2, 0, false, false, true));
            if (damageTick) target.hurt(level.damageSources().magic(), 4.0F);
        }
        for (var entry : new ArrayList<>(zone.slowedEntities.entrySet())) {
            if (!inside.contains(entry.getKey())) {
                AttributeInstance movement = entry.getValue().getAttribute(Attributes.MOVEMENT_SPEED);
                if (movement != null) movement.removeModifier(zone.slowModifierId);
                zone.slowedEntities.remove(entry.getKey());
            }
        }
        if (damageTick) zone.nextDamageTick = now + 20L;
    }

    /**
     * Best-effort classification of entities that count as "friendly" and are spared by
     * Thunder when friendly fire is disabled. Uses only APIs that are stable across
     * versions: {@code Animal} covers passive animals and tamed pets, while mounts and
     * villagers are matched by their entity description id so that package/class renames
     * (e.g. the 26.x entity refactor) cannot break compilation. Hostile monsters fall
     * through and remain valid Thunder targets.
     */
    private static boolean isFriendlyMob(LivingEntity target) {
        if (target instanceof net.minecraft.world.entity.animal.Animal) return true;
        // Match mounts/villagers by class name (Object.getClass is version-independent).
        String cn = target.getClass().getName();
        return cn.contains("Villager") || cn.contains("Horse") || cn.contains("Donkey")
            || cn.contains("Mule") || cn.contains("Llama") || cn.contains("Camel");
    }

    private static void clearThunderZone(TimedState state) {
        ThunderZone zone = state.thunderZone;
        if (zone == null) return;
        for (LivingEntity entity : zone.slowedEntities.values()) {
            AttributeInstance movement = entity.getAttribute(Attributes.MOVEMENT_SPEED);
            if (movement != null) movement.removeModifier(zone.slowModifierId);
        }
        zone.slowedEntities.clear();
        state.thunderZone = null;
    }

    /** Starts a self-selected, server-validated teleport cast to a block within a 50x50 horizontal square. */
    public static boolean beginTeleport(ServerPlayer player, BlockPos selectedBlock) {
        PlayerSkillData playerData = data(player);
        TimedState state = timed(player);
        long now = player.level().getGameTime();
        if (!playerData.canActivate(SkillType.TELEPORT, now) || state.teleportCastUntil > now
                || state.teleportRecoveryUntil > now) return false;
        BlockPos origin = player.blockPosition();
        if (Math.abs(selectedBlock.getX() - origin.getX()) > 25
                || Math.abs(selectedBlock.getZ() - origin.getZ()) > 25
                || !player.level().hasChunkAt(selectedBlock)) return false;
        if (!(player.level() instanceof ServerLevel level)) return false;
        BlockPos landing = findSafeLanding(level, selectedBlock);
        if (landing == null || !playerData.beginCooldownTicks(SkillType.TELEPORT, now, 1900)) return false;
        state.teleportTarget = selectedBlock.immutable();
        state.teleportCastUntil = now + 60L;
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("SkillCraft：传送蓄力中（3 秒）"));
        return true;
    }

    private static BlockPos findSafeLanding(ServerLevel level, BlockPos selected) {
        BlockPos base = selected.above();
        for (int offset = 0; offset <= 3; offset++) {
            BlockPos feet = base.above(offset);
            BlockPos head = feet.above();
            BlockPos floor = feet.below();
            if (!level.hasChunkAt(feet) || !level.hasChunkAt(head)) continue;
            if (level.getWorldBorder().isWithinBounds(feet)
                    && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(head).getCollisionShape(level, head).isEmpty()
                    && !level.getBlockState(floor).getCollisionShape(level, floor).isEmpty()) {
                return feet;
            }
        }
        return null;
    }

    private static void tickTeleport(ServerPlayer player, TimedState state, long now) {
        if (state.teleportCastUntil <= 0L) {
            if (state.teleportRecoveryUntil > now && now % 5L == 0L
                    && player.level() instanceof ServerLevel recoveryLevel) {
                recoveryLevel.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0,
                    player.getZ(), 3, 0.25, 0.35, 0.25, 0.04);
            }
            return;
        }
        if (now < state.teleportCastUntil) {
            if (now % 5L == 0L && player.level() instanceof ServerLevel level && state.teleportTarget != null) {
                level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(),
                    8, 0.35, 0.5, 0.35, 0.08);
                level.sendParticles(ParticleTypes.PORTAL, state.teleportTarget.getX() + 0.5,
                    state.teleportTarget.getY() + 1.0, state.teleportTarget.getZ() + 0.5,
                    8, 0.35, 0.5, 0.35, 0.08);
            }
            return;
        }
        BlockPos selected = state.teleportTarget;
        state.teleportCastUntil = 0L;
        state.teleportTarget = null;
        state.teleportRecoveryUntil = now + 60L;
        BlockPos landing = selected != null && player.level() instanceof ServerLevel level
            ? findSafeLanding(level, selected) : null;
        if (landing != null && player.isAlive() && data(player).isEnabled(SkillType.TELEPORT)) {
            player.teleportTo(landing.getX() + 0.5, landing.getY(), landing.getZ() + 0.5);
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("SkillCraft：传送完成"));
            if (player.level() instanceof ServerLevel level) {
                level.sendParticles(ParticleTypes.PORTAL, landing.getX() + 0.5, landing.getY() + 1.0,
                    landing.getZ() + 0.5, 24, 0.6, 0.8, 0.6, 0.12);
            }
        } else {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("SkillCraft：目的地已不安全，传送取消"));
        }
    }

    private record RewindSnapshot(float health, List<MobEffectInstance> effects,
                                  double x, double y, double z, float yaw, float pitch) {
        static RewindSnapshot capture(ServerPlayer player) {
            Collection<MobEffectInstance> active = player.getActiveEffects();
            List<MobEffectInstance> copy = new ArrayList<>(active.size());
            for (MobEffectInstance effect : active) copy.add(new MobEffectInstance(effect));
            return new RewindSnapshot(player.getHealth(), copy, player.getX(), player.getY(),
                player.getZ(), player.getYRot(), player.getXRot());
        }

        void restorePosition(ServerPlayer player) {
            player.teleportTo(x, y, z);
            player.setYRot(yaw);
            player.setXRot(pitch);
        }

        void restoreAuto(ServerPlayer player) {
            restorePosition(player);
            player.setHealth(Math.max(1.0F, Math.min(health * 0.5F, player.getMaxHealth())));
        }

        void restore(ServerPlayer player) {
            restorePosition(player);
            player.setHealth(Math.min(health, player.getMaxHealth()));
            player.removeAllEffects();
            for (MobEffectInstance effect : effects) {
                player.addEffect(new MobEffectInstance(effect));
            }
        }
    }
}
