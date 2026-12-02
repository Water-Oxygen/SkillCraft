package com.wateroxygen.skillcraft.skill;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class SkillRuntimeTest {
    @Test
    void externalInvisibilityIsNotTreatedAsSkillCraftInvisibility() {
        assertFalse(SkillInvisibilityRules.isActive(0L, 100L));
    }

    @Test
    void activeSkillInvisibilityIsRecognizedUntilItsDeadline() {
        assertTrue(SkillInvisibilityRules.isActive(101L, 100L));
        assertFalse(SkillInvisibilityRules.isActive(100L, 100L));
        assertFalse(SkillInvisibilityRules.isActive(99L, 100L));
    }
}
