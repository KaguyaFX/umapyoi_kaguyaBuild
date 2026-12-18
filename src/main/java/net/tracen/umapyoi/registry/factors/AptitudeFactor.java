package net.tracen.umapyoi.registry.factors;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.utils.Aptitude;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.Surface;

public class AptitudeFactor extends UmaFactor {
    private final boolean surface;
    private final int index;

    public AptitudeFactor(Surface surface) {
        super(FactorType.APTITUDE);
        this.surface = true;
        this.index = surface.ordinal();
    }

    public AptitudeFactor(Distance distance) {
        super(FactorType.APTITUDE);
        this.surface = false;
        this.index = distance.ordinal();
    }

    public Aptitude getGrade(Aptitude[] surfaces, Aptitude[] distances) {
        return (surface ? surfaces : distances)[index];
    }

    /** Each step raises one grade up to A; from A to S takes three steps. */
    public void raise(Aptitude[] surfaces, Aptitude[] distances, int steps) {
        Aptitude[] grades = surface ? surfaces : distances;
        int grade = grades[index].ordinal();
        if (grade >= Aptitude.S.ordinal())
            return;
        int toA = Math.min(steps, Aptitude.A.ordinal() - grade);
        grade += toA;
        if (grade == Aptitude.A.ordinal() && steps - toA >= STEPS_TO_S)
            grade = Aptitude.S.ordinal();
        grades[index] = Aptitude.values()[grade];
    }

    private static final int STEPS_TO_S = 3;

    @Override
    public void applyFactor(ItemStack soul, UmaFactorStack stack) {
        // Inheritance needs the combined levels of this aptitude to count the steps.
    }

    @Override
    public Component getDescription(UmaFactorStack stack) {
        return this.getFullDescription(stack.getLevel());
    }
}
