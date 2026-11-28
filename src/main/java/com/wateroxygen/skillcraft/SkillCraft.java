package com.wateroxygen.skillcraft;

import org.slf4j.Logger;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/**
 * Main entry point for SkillCraft.
 *
 * The first development milestone establishes a clean NeoForge 26.3
 * project and CI build. Gameplay systems are added in subsequent commits.
 */
@Mod(SkillCraft.MOD_ID)
public final class SkillCraft {
    public static final String MOD_ID = "skillcraft";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SkillCraft(IEventBus modEventBus, ModContainer modContainer) {
        LOGGER.info("SkillCraft {} initialized", "0.1.0");
    }
}
