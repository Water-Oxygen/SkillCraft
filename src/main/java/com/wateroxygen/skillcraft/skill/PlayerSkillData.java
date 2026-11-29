package com.wateroxygen.skillcraft.skill;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Runtime state for one player's SkillCraft abilities.
 *
 * This class intentionally contains no client-only references. It is designed
 * to be owned and mutated by the logical server; persistence and packet
 * synchronization are added by the integration layer.
 */
public final class PlayerSkillData {
    public static final float MAX_FLIGHT_ENERGY = 8.0F;
    private static final float FLIGHT_DRAIN_PER_TICK = 1.0F / 20.0F;
    private static final float FLIGHT_REGEN_PER_TICK = 0.4F / 20.0F;
    private static final long REGEN_DELAY_TICKS = 100L;

    private final Map<SkillType, Boolean> enabled = new EnumMap<>(SkillType.class);
    private final Map<SkillType, Long> cooldownEndsAt = new EnumMap<>(SkillType.class);

    private float flightEnergy = MAX_FLIGHT_ENERGY;
    private long lastFlightTick = Long.MIN_VALUE;
    private long lastFlightUseTick = Long.MIN_VALUE;

    public PlayerSkillData() {
        for (SkillType skill : SkillType.values()) {
            enabled.put(skill, Boolean.TRUE);
            cooldownEndsAt.put(skill, 0L);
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
        return isEnabled(skill) && gameTime >= cooldownEndsAt.getOrDefault(skill, 0L);
    }

    public boolean beginCooldown(SkillType skill, long gameTime) {
        Objects.requireNonNull(skill);
        if (!canActivate(skill, gameTime)) {
            return false;
        }
        cooldownEndsAt.put(skill, gameTime + skill.cooldownTicks());
        return true;
    }

    public int remainingCooldownTicks(SkillType skill, long gameTime) {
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
        return flightEnergy;
    }

    public boolean hasFlightEnergy() {
        return flightEnergy > 0.0F;
    }

    /**
     * Advances flight energy once per server tick. Returns true when the
     * player has enough energy to keep using powered flight for this tick.
     */
    public boolean tickFlightEnergy(long gameTime, boolean usingPoweredFlight) {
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

    public void setFlightEnergy(float value) {
        if (!Float.isFinite(value)) {
            return;
        }
        flightEnergy = Math.max(0.0F, Math.min(MAX_FLIGHT_ENERGY, value));
    }
}
