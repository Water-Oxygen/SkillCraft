package com.wateroxygen.skillcraft.skill;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

import net.minecraft.nbt.CompoundTag;

/**
 * Runtime state for one player's SkillCraft abilities.
 *
 * This class intentionally contains no client-only references. It is designed
 * to be owned and mutated by the logical server; persistence and packet
 * synchronization are added by the integration layer.
 */
public final class PlayerSkillData {
    public static final float MAX_FLIGHT_ENERGY = 8.0F;
    public static final float MAX_DODGE_ENERGY = 10.0F;
    private static final float FLIGHT_DRAIN_PER_TICK = 1.0F / 20.0F;
    private static final float FLIGHT_REGEN_PER_TICK = 0.4F / 20.0F;
    private static final long REGEN_DELAY_TICKS = 50L;

    private final Map<SkillType, Boolean> enabled = new EnumMap<>(SkillType.class);
    private final Map<SkillType, Long> cooldownEndsAt = new EnumMap<>(SkillType.class);

    private SkillMode skillMode = SkillMode.BALANCED;
    private boolean noCooldown = false;
    private float flightEnergy = MAX_FLIGHT_ENERGY;
    private long lastFlightTick = Long.MIN_VALUE;
    private long lastFlightUseTick = Long.MIN_VALUE;
    private float dodgeEnergy = MAX_DODGE_ENERGY;
    private long lastDodgeDamageTick = Long.MIN_VALUE;
    private boolean passiveDodge = false;
    // Off by default: Thunder must not harm the caster's pets, mounts or villagers
    // unless the player explicitly enables friendly fire.
    private boolean thunderFriendlyFire = false;

    public PlayerSkillData() {
        for (SkillType skill : SkillType.values()) {
            enabled.put(skill, Boolean.TRUE);
            cooldownEndsAt.put(skill, 0L);
        }
    }

    public SkillMode skillMode() {
        return skillMode;
    }

    public void setSkillMode(SkillMode mode) {
        skillMode = Objects.requireNonNull(mode);
    }

    public boolean noCooldown() {
        return noCooldown;
    }

    public void setNoCooldown(boolean enabled) {
        noCooldown = enabled;
    }

    public float dodgeEnergy() { return dodgeEnergy; }

    public boolean passiveDodge() { return passiveDodge; }

    public void setPassiveDodge(boolean value) { passiveDodge = value; }

    public boolean thunderFriendlyFire() { return thunderFriendlyFire; }

    public void setThunderFriendlyFire(boolean value) { thunderFriendlyFire = value; }

    public boolean consumeDodgeEnergy(float amount) {
        if (!Float.isFinite(amount) || amount < 0.0F || dodgeEnergy + 1.0E-5F < amount) return false;
        dodgeEnergy = Math.max(0.0F, dodgeEnergy - amount);
        return true;
    }

    public void recordDodgeDamage(long gameTime) {
        lastDodgeDamageTick = gameTime;
    }

    /** Regenerates 0.25 energy per second after five seconds without incoming damage. */
    public void tickDodgeEnergy(long gameTime) {
        if (lastDodgeDamageTick == Long.MIN_VALUE || gameTime - lastDodgeDamageTick >= 100L) {
            dodgeEnergy = Math.min(MAX_DODGE_ENERGY, dodgeEnergy + 0.25F / 20.0F);
        }
    }

    public boolean isEnabled(SkillType skill) {
        return Boolean.TRUE.equals(enabled.get(Objects.requireNonNull(skill)));
    }

    public void setEnabled(SkillType skill, boolean value) {
        enabled.put(Objects.requireNonNull(skill), value);
    }

    public void toggle(SkillType skill) {
        setEnabled(skill, !isEnabled(skill));
    }

    public boolean canActivate(SkillType skill, long gameTime) {
        Objects.requireNonNull(skill);
        return isEnabled(skill) && (noCooldown || gameTime >= cooldownEndsAt.getOrDefault(skill, 0L));
    }

    public boolean beginCooldown(SkillType skill, long gameTime) {
        return beginCooldown(skill, gameTime, 1);
    }

    /** Starts the normal cooldown multiplied for automatic emergency activation. */
    public boolean beginCooldown(SkillType skill, long gameTime, int multiplier) {
        return beginCooldownTicks(skill, gameTime, skill.cooldownTicks() * multiplier);
    }

    public boolean beginCooldownTicks(SkillType skill, long gameTime, int durationTicks) {
        Objects.requireNonNull(skill);
        if (!canActivate(skill, gameTime) || durationTicks < 0) return false;
        cooldownEndsAt.put(skill, noCooldown ? gameTime : gameTime + durationTicks);
        return true;
    }

    public void reduceRemainingCooldown(SkillType skill, long gameTime, int ticks) {
        if (noCooldown || ticks <= 0) return;
        long remaining = Math.max(0L, cooldownEndsAt.getOrDefault(skill, 0L) - gameTime);
        cooldownEndsAt.put(skill, gameTime + Math.max(0L, remaining - ticks));
    }

    public int remainingCooldownTicks(SkillType skill, long gameTime) {
        if (noCooldown) return 0;
        long remaining = cooldownEndsAt.getOrDefault(Objects.requireNonNull(skill), 0L) - gameTime;
        return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, remaining));
    }

    /** Halves the remaining cooldown, used by the invisibility skill's takedown bonus. */
    public void halveRemainingCooldown(SkillType skill, long gameTime) {
        Objects.requireNonNull(skill);
        long remaining = Math.max(0L, cooldownEndsAt.getOrDefault(skill, 0L) - gameTime);
        cooldownEndsAt.put(skill, gameTime + (remaining / 2L));
    }

    public float flightEnergy() {
        return noCooldown ? 999.0F : flightEnergy;
    }

    public boolean hasFlightEnergy() {
        return noCooldown || flightEnergy > 0.0F;
    }

    public boolean consumeFlightEnergy(float amount, long gameTime) {
        if (noCooldown) return true;
        if (!Float.isFinite(amount) || amount < 0.0F || flightEnergy + 1.0E-5F < amount) return false;
        flightEnergy = Math.max(0.0F, flightEnergy - amount);
        lastFlightUseTick = gameTime;
        lastFlightTick = gameTime;
        return true;
    }

    /**
     * Advances flight energy once per server tick. Returns true when the
     * player has enough energy to keep using powered flight for this tick.
     */
    public boolean tickFlightEnergy(long gameTime, boolean usingPoweredFlight) {
        if (noCooldown) return true;
        if (usingPoweredFlight) {
            lastFlightTick = gameTime;
            lastFlightUseTick = gameTime;
            flightEnergy = Math.max(0.0F, flightEnergy - FLIGHT_DRAIN_PER_TICK);
            return flightEnergy > 0.0F;
        }

        if (lastFlightUseTick == Long.MIN_VALUE
                || gameTime - lastFlightUseTick >= REGEN_DELAY_TICKS) {
            flightEnergy = Math.min(MAX_FLIGHT_ENERGY, flightEnergy + FLIGHT_REGEN_PER_TICK);
        }
        lastFlightTick = gameTime;
        return false;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        for (SkillType skill : SkillType.values()) {
            tag.putBoolean("enabled_" + skill.id(), isEnabled(skill));
            tag.putLong("cooldown_" + skill.id(), cooldownEndsAt.getOrDefault(skill, 0L));
        }
        tag.putString("skill_mode", skillMode.name().toLowerCase(java.util.Locale.ROOT));
        tag.putBoolean("no_cooldown", noCooldown);
        tag.putFloat("flight_energy", flightEnergy);
        tag.putLong("last_flight_use_tick", lastFlightUseTick);
        tag.putFloat("dodge_energy", dodgeEnergy);
        tag.putLong("last_dodge_damage_tick", lastDodgeDamageTick);
        tag.putBoolean("passive_dodge", passiveDodge);
        tag.putBoolean("thunder_friendly_fire", thunderFriendlyFire);
        return tag;
    }

    public void load(CompoundTag tag) {
        for (SkillType skill : SkillType.values()) {
            enabled.put(skill, tag.getBooleanOr("enabled_" + skill.id(), true));
            cooldownEndsAt.put(skill, tag.getLongOr("cooldown_" + skill.id(), 0L));
        }
        try {
            skillMode = SkillMode.byId(tag.getStringOr("skill_mode", "balanced"));
        } catch (IllegalArgumentException ignored) {
            skillMode = SkillMode.BALANCED;
        }
        noCooldown = tag.getBooleanOr("no_cooldown", false);
        setFlightEnergy(tag.getFloatOr("flight_energy", MAX_FLIGHT_ENERGY));
        lastFlightUseTick = tag.getLongOr("last_flight_use_tick", Long.MIN_VALUE);
        setDodgeEnergy(tag.getFloatOr("dodge_energy", MAX_DODGE_ENERGY));
        lastDodgeDamageTick = tag.getLongOr("last_dodge_damage_tick", Long.MIN_VALUE);
        passiveDodge = tag.getBooleanOr("passive_dodge", false);
        thunderFriendlyFire = tag.getBooleanOr("thunder_friendly_fire", false);
    }

    public void setDodgeEnergy(float value) {
        if (Float.isFinite(value)) dodgeEnergy = Math.max(0.0F, Math.min(MAX_DODGE_ENERGY, value));
    }

    public void setFlightEnergy(float value) {
        if (!Float.isFinite(value)) {
            return;
        }
        flightEnergy = Math.max(0.0F, Math.min(MAX_FLIGHT_ENERGY, value));
    }
}
