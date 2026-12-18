package net.tracen.umapyoi.registry.factors;

import java.util.Random;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.utils.Inheritance;
import net.tracen.umapyoi.utils.UmaSoulUtils;

public class ExtraStatusFactor extends UmaFactor {

    private final int statusType;

    public ExtraStatusFactor(int type) {
        super(FactorType.EXTRASTATUS);
        this.statusType = type;
    }

    @Override
    public void applyFactor(ItemStack soul, UmaFactorStack stack) {
        int level = stack.getLevel();
        var chance = stack.getLevel() * 0.33;
        Random rand = new Random();
        for (int roll = 1; roll < stack.getLevel(); roll++) {
            if (rand.nextFloat() > chance)
                level--;
        }
        addStatus(soul, level);
    }

    /** What so many levels are worth: one each, or 100 action points. */
    public int getAmount(int level) {
        return this.statusType == 3 ? level * 100 : level;
    }

    /** What a factor of this level gives; the second level is lost one time in three. */
    public Inheritance.Range getRange(int level) {
        return new Inheritance.Range(getAmount(level == 2 ? 1 : level), getAmount(level));
    }

    public void addStatus(ItemStack soul, int level) {
        switch (this.statusType) {
        case 0 -> UmaSoulUtils.setPhysique(soul, Math.min(5, UmaSoulUtils.getPhysique(soul) + level));
        case 1 -> UmaSoulUtils.setLearningTimes(soul, UmaSoulUtils.getLearningTimes(soul) + level);
        case 2 -> UmaSoulUtils.setSkillSlots(soul, UmaSoulUtils.getSkillSlots(soul) + level);
        case 3 -> UmaSoulUtils.setExtraActionPoint(soul, UmaSoulUtils.getExtraActionPoint(soul) + getAmount(level));
        default -> throw new IllegalArgumentException("Unexpected value: " + this.statusType);
        }
    }

    @Override
    public Component getDescription(UmaFactorStack stack) {
        return this.getFullDescription(stack.getLevel());
    }

}
