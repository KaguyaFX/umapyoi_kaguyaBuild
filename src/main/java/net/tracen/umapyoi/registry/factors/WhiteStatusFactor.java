package net.tracen.umapyoi.registry.factors;

import java.util.Random;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.registry.umadata.UmaDataBasicStatus;
import net.tracen.umapyoi.utils.UmaSoulUtils;
import net.tracen.umapyoi.utils.UmaStatusUtils.StatusType;

public class WhiteStatusFactor extends UmaFactor {

    private final StatusType statusType;

    public WhiteStatusFactor(StatusType status) {
        super(FactorType.OTHER);
        this.statusType = status;
    }

    @Override
    public void applyFactor(ItemStack soul, UmaFactorStack stack) {
        int bonus = 0;
        Random rand = new Random();
        for (int roll = 0; roll < stack.getLevel(); roll++) {
            if (rand.nextBoolean())
                bonus++;
        }
        int[] caps = UmaSoulUtils.getMaxProperty(soul).toArray();
        int index = statusType.getId();
        caps[index] = Math.min(UmaSoulUtils.MAX_PROPERTY, caps[index] + bonus);
        soul.set(DataComponentsTypeRegistry.UMADATA_MAX_BASIC_STATUS, UmaDataBasicStatus.init(caps));
    }

    @Override
    public Component getDescription(UmaFactorStack stack) {
        return this.getFullDescription(stack.getLevel());
    }

}
