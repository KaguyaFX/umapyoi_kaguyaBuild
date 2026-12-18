package net.tracen.umapyoi.item.factor;

import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/** What the soul born from two wills gets, and from whom. blank: the faded soul in the statue, or empty. Drawn by FoalCardClient. */
public record FoalCard(ItemStack blank, ItemStack left, ItemStack right) implements TooltipComponent {}
