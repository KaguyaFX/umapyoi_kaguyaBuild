package net.tracen.umapyoi.race;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.CustomSkill;
import net.tracen.umapyoi.registry.skills.SkillType;
import net.tracen.umapyoi.utils.UmaSkillUtils;

/** A skill on a runner's plate. Only a named skill needs more than its id on the wire. */
public record RaceSkillInfo(ResourceLocation id, String customName, SkillType type) {
    public static final StreamCodec<FriendlyByteBuf, RaceSkillInfo> STREAM = StreamCodec.of(RaceSkillInfo::write, RaceSkillInfo::read);

    public static RaceSkillInfo of(ItemStack soul, ResourceLocation id) {
        String name = id.equals(UmaSkillRegistry.CUSTOM_SKILL.getId()) ? CustomSkill.of(soul).name() : "";
        return new RaceSkillInfo(id, name, UmaSkillUtils.type(soul, id));
    }

    public Component name() {
        return customName.isEmpty() ? UmaSkillRegistry.REGISTRY.get(id).getDescription() : Component.literal(customName);
    }

    private static RaceSkillInfo read(FriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        if (id.equals(UmaSkillRegistry.CUSTOM_SKILL.getId()))
            return new RaceSkillInfo(id, buf.readUtf(2 * CustomSkill.NAME_LENGTH), buf.readEnum(SkillType.class));
        return of(ItemStack.EMPTY, id);
    }

    private static void write(FriendlyByteBuf buf, RaceSkillInfo skill) {
        buf.writeResourceLocation(skill.id);
        if (skill.id.equals(UmaSkillRegistry.CUSTOM_SKILL.getId())) {
            buf.writeUtf(skill.customName, 2 * CustomSkill.NAME_LENGTH);
            buf.writeEnum(skill.type);
        }
    }
}
