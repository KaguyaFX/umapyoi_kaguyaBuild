package net.tracen.umapyoi.item;

import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/** Carries a skill book or a soul with her own skill to its tooltip renderer. */
public record SkillBookCard(ItemStack stack) implements TooltipComponent {}
