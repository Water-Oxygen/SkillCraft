package com.wateroxygen.skillcraft.skill;

/** Selects the global strength profile used by all skills for one player. */
public enum SkillMode {
    BALANCED,
    OVERPOWERED;

    public static SkillMode byId(String id) {
        return switch (id.toLowerCase(java.util.Locale.ROOT)) {
            case "balanced" -> BALANCED;
            case "overpowered" -> OVERPOWERED;
            default -> throw new IllegalArgumentException("Unknown SkillCraft mode: " + id);
        };
    }
}