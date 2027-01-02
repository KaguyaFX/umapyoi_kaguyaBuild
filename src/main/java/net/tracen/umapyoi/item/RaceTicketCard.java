package net.tracen.umapyoi.item;

import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/**
 * A race ticket's tooltip as one drawn card instead of a column of text lines.
 * Drawn by {@link net.tracen.umapyoi.client.tooltip.RaceTicketCardClient}.
 */
public record RaceTicketCard(ItemStack stack) implements TooltipComponent {
    /** Off: text lines instead of the card. */
    public static boolean enabled = true;
}
