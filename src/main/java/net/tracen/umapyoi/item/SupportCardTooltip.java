package net.tracen.umapyoi.item;

import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/** Carries the support card stack to its tooltip renderer. */
public record SupportCardTooltip(ItemStack stack) implements TooltipComponent {}
