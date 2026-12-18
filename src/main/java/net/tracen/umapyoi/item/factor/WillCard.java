package net.tracen.umapyoi.item.factor;

import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/** A will's tooltip: her factors, her parents' and, with Shift, the white ones. Drawn by WillCardClient. */
public record WillCard(ItemStack will) implements TooltipComponent {}
