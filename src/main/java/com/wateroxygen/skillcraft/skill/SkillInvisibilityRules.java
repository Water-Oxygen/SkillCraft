package com.wateroxygen.skillcraft.skill;

/**
 * Pure timing rules for SkillCraft-owned invisibility.
 *
 * Kept separate from SkillRuntime so unit tests do not need to load
 * Minecraft/NeoForge runtime classes just to verify the expiry boundary.
 */
final class SkillInvisibilityRules {
    private SkillInvisibilityRules() {
    }

    static boolean isActive(long expiresAt, long gameTime) {
        return expiresAt > gameTime;
    }
}
