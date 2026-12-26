package net.tracen.umapyoi.utils;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.tracen.umapyoi.events.SkillEvent;
import net.tracen.umapyoi.item.ItemRegistry;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.item.data.DataLocation;
import net.tracen.umapyoi.registry.TrainingSupportRegistry;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.CustomSkill;
import net.tracen.umapyoi.registry.skills.SkillType;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.registry.training.SupportStack;
import net.tracen.umapyoi.registry.training.card.SupportEntry;
import net.tracen.umapyoi.registry.umadata.UmaData;

public class UmaSkillUtils {

    public static Component name(ItemStack soul, ResourceLocation id) {
        if (id.equals(UmaSkillRegistry.CUSTOM_SKILL.getId())) {
            CustomSkill skill = CustomSkill.of(soul);
            if (skill != CustomSkill.PLAIN)
                return Component.literal(skill.name());
        }
        UmaSkill skill = UmaSkillRegistry.REGISTRY.get(id);
        return skill == null ? Component.literal(id.toString()) : skill.getDescription();
    }

    public static int actionPoints(ItemStack soul, ResourceLocation id) {
        return id.equals(UmaSkillRegistry.CUSTOM_SKILL.getId()) ? CustomSkill.of(soul).actionPoints()
                : UmaSkillRegistry.REGISTRY.get(id).getActionPoint();
    }

    /** What using it takes. Her own skill can be used however few points she can hold: with a full bar, and it takes them all. */
    public static int taken(ItemStack soul, ResourceLocation id, int cost, Registry<UmaData> registry) {
        int max = UmaSoulUtils.getMaxActionPoint(soul);
        return cost > max && id.equals(UmaSoulUtils.ownSkill(soul, registry)) ? max : cost;
    }

    public static SkillType type(ItemStack soul, ResourceLocation id) {
        return id.equals(UmaSkillRegistry.CUSTOM_SKILL.getId()) ? CustomSkill.of(soul).type()
                : UmaSkillRegistry.REGISTRY.get(id).getType();
    }

    public static SupportStack getSkillSupport(UmaSkill skill) {
        if (skill == null)
            return SupportStack.EMPTY;
        SupportStack result = new SupportStack(TrainingSupportRegistry.SKILL_SUPPORT.get(), 1);
        result.getOrCreateTag().putString("skill", UmaSkillRegistry.REGISTRY.getKey(skill).toString());
        return result;
    }

    public static SupportEntry getSkillSupportEnrty(ResourceLocation skill) {
        if (skill == null)
            return null;
        SupportEntry result = new SupportEntry(TrainingSupportRegistry.SKILL_SUPPORT.getId(), 1);
        result.getOrCreateTag().putString("skill", skill.toString());
        return result;
    }

    public static ItemStack getSkillBook(UmaSkill skill) {
        if (skill == null || skill == UmaSkillRegistry.CUSTOM_SKILL.get())
            return ItemStack.EMPTY;
        ItemStack result = new ItemStack(ItemRegistry.SKILL_BOOK.get());
        result.update(DataComponentsTypeRegistry.DATA_LOCATION, new DataLocation(UmaSkillRegistry.BASIC_PACE.getId()), 
        		loc -> new DataLocation(UmaSkillRegistry.REGISTRY.getKey(skill)));
        return result;
    }
    
    public static void syncActionPoint(ItemStack stack) {
        UmaSoulUtils.setActionPoint(stack, UmaSoulUtils.getMaxActionPoint(stack));
    }

    public static void learnSkill(ItemStack stack, ResourceLocation skill) {
        if (UmaSkillRegistry.CUSTOM_SKILL.getId().equals(skill) || !UmaSoulUtils.hasEmptySkillSlot(stack))
            return;
        if (skill != null && UmaSkillRegistry.REGISTRY.containsKey(skill)) {
            UmaSkill skillItem = UmaSkillRegistry.REGISTRY.get(skill);
            if(skillItem.getUpperSkill() !=null)
                if (hasLearnedSkill(stack, skillItem.getUpperSkill()))
                    return;
            
            int lowerSkillIndex = getLowerSkillIndex(stack, skill);
            if (lowerSkillIndex != -1)
            	UmaSoulUtils.setSkill(stack, lowerSkillIndex, skill);
            
            if (!hasLearnedSkill(stack, skill))
                UmaSoulUtils.addSkill(stack, skill);
            
        }
        NeoForge.EVENT_BUS.post(new SkillEvent.LearnSkillEvent(skill, stack));
    }

    public static boolean hasLearnedSkill(ItemStack stack, ResourceLocation skill) {
        List<ResourceLocation> skills = UmaSoulUtils.getSkills(stack);
        return skills.contains(skill);
    }

    /** Whether the soul has this survival effect directly or through any chain of included skills. */
    public static boolean hasSkillEffect(ItemStack soul, ResourceLocation skill) {
        List<ResourceLocation> skills = new ArrayList<>(UmaSoulUtils.getSkills(soul));
        for (int i = 0; i < skills.size(); i++) {
            ResourceLocation id = skills.get(i);
            if (id.equals(skill))
                return true;
            // A soul may still carry a skill that no longer exists.
            UmaSkill known = UmaSkillRegistry.REGISTRY.get(id);
            if (known == null)
                continue;
            for (ResourceLocation included : known.getIncludedSkills())
                if (!skills.contains(included))
                    skills.add(included);
        }
        return false;
    }
    
    public static int getLowerSkillIndex(ItemStack stack, ResourceLocation skill) {
    	List<ResourceLocation> skills = UmaSoulUtils.getSkills(stack);
        UmaSkill target = null;
        for(int i = 0;i<skills.size();i++) {
            target = UmaSkillRegistry.REGISTRY.get(skills.get(i));
            if(target.getUpperSkill() == null)
                continue;
            if(target !=null && target.getUpperSkill().equals(skill))
                return i;
        }
        // if doesn't have lower skill, return -1 for mark.
        return -1;
    }

}
