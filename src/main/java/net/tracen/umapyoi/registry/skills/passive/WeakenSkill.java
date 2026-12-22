package net.tracen.umapyoi.registry.skills.passive;

import net.tracen.umapyoi.registry.skills.SkillRarity;
import net.tracen.umapyoi.registry.skills.SkillType;

/** A passive drawback imposed by a race. */
public class WeakenSkill extends PassiveSkill {
    /** A purple skill that only a race can give. */
    public WeakenSkill() {
        super(new Builder().rarity(SkillRarity.WEAKEN).raceImposed());
    }

    /** Uses the drawback icon. */
    @Override
    public SkillType getType() {
        return SkillType.WEAKEN;
    }
}
