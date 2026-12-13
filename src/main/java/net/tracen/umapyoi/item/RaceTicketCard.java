package net.tracen.umapyoi.item;

import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/**
 * PROTOTYPE (feat/info-cards): a race ticket's tooltip as one drawn card instead of a column of text lines.
 * Drawn by {@link net.tracen.umapyoi.client.tooltip.RaceTicketCardClient}; grey boxes for now, the art comes later.
 */
public record RaceTicketCard(ItemStack stack) implements TooltipComponent {
    /** Off: the old text lines. The screenshot check flips it to show both. */
    public static boolean enabled = true;
}
