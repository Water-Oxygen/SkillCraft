package com.wateroxygen.skillcraft.item;

import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registry for SkillCraft's non-stackable flight wing token. */
public final class SkillItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("skillcraft");
    public static final DeferredItem<Item> FLIGHT_WING =
        ITEMS.registerSimpleItem("flight_wing", properties -> properties.stacksTo(1));

    private SkillItems() {}
}
