package net.tracen.umapyoi.item;

import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/** Carries the skill book stack to its tooltip renderer. */
public record SkillBookCard(ItemStack stack) implements TooltipComponent {}
