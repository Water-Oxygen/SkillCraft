package com.wateroxygen.skillcraft.skill;

/**
 * Authoritative definitions for the eight player abilities.
 * Durations and cooldowns are expressed in game ticks (20 ticks = 1 second).
 */
public enum SkillType {
    DODGE("dodge", 300, 0),
    FLIGHT_WING("flight_wing", 0, 0),
    HEAL("heal", 360, 0),
    INVISIBILITY("invisibility", 500, 200),
    SHIELD("shield", 700, 600),
    REWIND("rewind", 900, 600),
    THUNDER("thunder", 2400, 600),
    TELEPORT("teleport", 1900, 120);

    private final String id;
    private final int cooldownTicks;
    private final int durationTicks;

    SkillType(String id, int cooldownTicks, int durationTicks) {
        this.id = id;
        this.cooldownTicks = cooldownTicks;
        this.durationTicks = durationTicks;
    }

    public String id() {
        return id;
    }

    public int cooldownTicks() {
        return cooldownTicks;
    }

    public int durationTicks() {
        return durationTicks;
    }

    public static SkillType byId(String id) {
        for (SkillType skill : values()) {
            if (skill.id.equals(id)) {
                return skill;
            }
        }
        throw new IllegalArgumentException("Unknown SkillCraft skill: " + id);
    }
}
