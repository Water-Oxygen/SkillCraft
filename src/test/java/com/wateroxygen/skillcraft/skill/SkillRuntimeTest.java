package com.wateroxygen.skillcraft.skill;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class SkillRuntimeTest {
    @Test
    void externalInvisibilityIsNotTreatedAsSkillCraftInvisibility() {
        assertFalse(SkillRuntime.isSkillInvisibilityActive(0L, 100L));
    }

    @Test
    void activeSkillInvisibilityIsRecognizedUntilItsDeadline() {
        assertTrue(SkillRuntime.isSkillInvisibilityActive(101L, 100L));
        assertFalse(SkillRuntime.isSkillInvisibilityActive(100L, 100L));
        assertFalse(SkillRuntime.isSkillInvisibilityActive(99L, 100L));
    }
}
