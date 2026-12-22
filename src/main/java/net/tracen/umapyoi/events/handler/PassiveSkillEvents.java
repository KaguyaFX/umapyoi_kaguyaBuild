package net.tracen.umapyoi.events.handler;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.data.tag.UmapyoiBlockTags;
import net.tracen.umapyoi.events.ApplyUmasoulAttributeEvent;
import net.tracen.umapyoi.race.RaceWorld;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.UmapyoiAttributesRegistry;
import net.tracen.umapyoi.registry.skills.SurvivalSkills;
import net.tracen.umapyoi.utils.UmaSkillUtils;
import net.tracen.umapyoi.utils.UmaSoulUtils;

@EventBusSubscriber
public class PassiveSkillEvents {
    public static final ResourceLocation SPRINT = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "sprint");

    public static final ResourceLocation SKILL_HEIGHT = 
    		ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "passive_skill_height");
    public static final ResourceLocation SKILL_TURF = 
    		ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "passive_skill_turf");
    public static final ResourceLocation SKILL_DIRT = 
    		ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "passive_skill_dirt");
    public static final ResourceLocation SKILL_SNOW = 
    		ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "passive_skill_snow");
    public static final ResourceLocation SKILL_IM = 
    		ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "passive_inquisitive_mind");
	
    @SubscribeEvent
    public static void testPassiveSkill_im(ApplyUmasoulAttributeEvent event) {
        var soul = event.getUmaSoul();
        if (UmaSkillUtils.hasSkillEffect(soul, UmaSkillRegistry.INQUISITIVE_MIND.getId())) {
            var stats = UmaSoulUtils.getProperty(soul);
            boolean better = stats.speed() >= SurvivalSkills.ATTACK_SPEED_THRESHOLD
                    && stats.wisdom() >= SurvivalSkills.ATTACK_SPEED_THRESHOLD;
            double bonus = better ? SurvivalSkills.BETTER_ATTACK_SPEED : SurvivalSkills.ATTACK_SPEED;
            event.getAttributes().put(Attributes.ATTACK_SPEED, new AttributeModifier(SKILL_IM, bonus, Operation.ADD_MULTIPLIED_TOTAL));
        }
    }
    
    @SubscribeEvent
    public static void testPassiveSkill_att(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        var soul = UmapyoiAPI.getUmaSoul(player);
        if (UmaSkillUtils.hasSkillEffect(soul, UmaSkillRegistry.DIG_SPEED.getId()))
            event.setNewSpeed(event.getOriginalSpeed() * SurvivalSkills.DIG_SPEED);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void sprintSpeedTick(EntityTickEvent.Post event) {
        var entity = event.getEntity();
        if (!(entity instanceof LivingEntity living)) return;
        AttributeInstance sprintSpeed = living.getAttribute(UmapyoiAttributesRegistry.SPRINT_SPEED);

        if(sprintSpeed == null)
            return;

        AttributeInstance movementSpeed = living.getAttribute(Attributes.MOVEMENT_SPEED);


        var speedModifier = new AttributeModifier(SPRINT,
                sprintSpeed.getValue() - sprintSpeed.getBaseValue()
                ,
                UmapyoiConfig.UMASOUL_SPEED_PRECENT_ENABLE.get() ? Operation.ADD_MULTIPLIED_TOTAL
                        : Operation.ADD_VALUE);

        if (UmapyoiAPI.getUmaSoul(living).isEmpty()) {
            movementSpeed.removeModifier(speedModifier);
            return;
        }

        if (living.isSprinting()) {
            if (movementSpeed.hasModifier(speedModifier.id())) {
                AttributeModifier oldModifier = movementSpeed.getModifier(speedModifier.id());
                if (oldModifier != null) {
                    if (oldModifier.amount() == speedModifier.amount() && oldModifier.operation() == speedModifier.operation()) {
                        return;
                    } else {
                        movementSpeed.removeModifier(speedModifier);
                    }
                }
            }
            movementSpeed.addTransientModifier(speedModifier);
        } else {
            movementSpeed.removeModifier(speedModifier);
        }
    }

    @SubscribeEvent
    public static void passiveStepHeight(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        AttributeInstance stepHeight = player.getAttribute(Attributes.STEP_HEIGHT);
        var heightModifier = new AttributeModifier(SKILL_HEIGHT, SurvivalSkills.STEP_HEIGHT, Operation.ADD_VALUE);
        if (UmapyoiAPI.getUmaSoul(player).isEmpty()) {
            stepHeight.removeModifier(heightModifier);
            return;
        }
        
        ItemStack soul = UmapyoiAPI.getUmaSoul(player);
        if (UmaSkillUtils.hasSkillEffect(soul, UmaSkillRegistry.MOUNTAIN_CLIMBER.getId())) {
            if (!stepHeight.hasModifier(SKILL_HEIGHT))
                stepHeight.addTransientModifier(heightModifier);
        } else {
            stepHeight.removeModifier(heightModifier);
        }
    }

    /*
     * Turf, Dirt and Snow Runner: faster on their ground. Not in the race world: the race sets the speed
     * there and these skills have race versions of their own (RaceSkills); a race course also mixes blocks,
     * so the speed-up would come and go stripe by stripe.
     */
    @SubscribeEvent
    public static void passiveTurfRunner(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        AttributeInstance movementSpeed = player.getAttribute(Attributes.MOVEMENT_SPEED);

        var test_speed = new AttributeModifier(SKILL_TURF, SurvivalSkills.TERRAIN_SPEED, Operation.ADD_MULTIPLIED_TOTAL);
        if (UmapyoiAPI.getUmaSoul(player).isEmpty() || RaceWorld.isRaceWorld(player.level())) {
            movementSpeed.removeModifier(test_speed);
            return;
        }

        BlockPos groundPos = player.getY() % 1 < 0.5 ? player.blockPosition().below() : player.blockPosition();
        BlockState groundBlock = player.level().getBlockState(groundPos);

        if (UmaSkillUtils.hasSkillEffect(UmapyoiAPI.getUmaSoul(player), UmaSkillRegistry.TURF_RUNNER.getId())) {
            handleMovementModifier(movementSpeed, test_speed, groundBlock, UmapyoiBlockTags.TRACK_TURF);
        }
    }
    
    @SubscribeEvent
    public static void passiveDirtRunner(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        AttributeInstance movementSpeed = player.getAttribute(Attributes.MOVEMENT_SPEED);

        var test_speed = new AttributeModifier(SKILL_DIRT, SurvivalSkills.TERRAIN_SPEED, Operation.ADD_MULTIPLIED_TOTAL);
        if (UmapyoiAPI.getUmaSoul(player).isEmpty() || RaceWorld.isRaceWorld(player.level())) {
            movementSpeed.removeModifier(test_speed);
            return;
        }

        BlockPos groundPos = player.getY() % 1 < 0.5 ? player.blockPosition().below() : player.blockPosition();
        BlockState groundBlock = player.level().getBlockState(groundPos);

        if (UmaSkillUtils.hasSkillEffect(UmapyoiAPI.getUmaSoul(player), UmaSkillRegistry.DIRT_RUNNER.getId())) {
            handleMovementModifier(movementSpeed, test_speed, groundBlock, UmapyoiBlockTags.TRACK_DIRT);
        }
    }
    
    @SubscribeEvent
    public static void passiveSnowRunner(PlayerTickEvent.Post event) {
    	var player = event.getEntity();
        AttributeInstance movementSpeed = player.getAttribute(Attributes.MOVEMENT_SPEED);

        var test_speed = new AttributeModifier(SKILL_SNOW, SurvivalSkills.TERRAIN_SPEED, Operation.ADD_MULTIPLIED_TOTAL);
        if (UmapyoiAPI.getUmaSoul(player).isEmpty() || RaceWorld.isRaceWorld(player.level())) {
            movementSpeed.removeModifier(test_speed);
            return;
        }

        BlockPos groundPos = player.getY() % 1 < 0.5 ? player.blockPosition().below() : player.blockPosition();
        BlockState groundBlock = player.level().getBlockState(groundPos);

        if (UmaSkillUtils.hasSkillEffect(UmapyoiAPI.getUmaSoul(player), UmaSkillRegistry.SNOW_RUNNER.getId())) {
            handleMovementModifier(movementSpeed, test_speed, groundBlock, player.getBlockStateOn(), UmapyoiBlockTags.TRACK_SNOW);
        }
    }

    private static void handleMovementModifier(AttributeInstance attribute, AttributeModifier modifier,
            BlockState groundBlock, TagKey<Block> tagIn) {
        handleMovementModifier(attribute, modifier, groundBlock, groundBlock, tagIn);
    }

    private static void handleMovementModifier(AttributeInstance attribute, AttributeModifier modifier,
            BlockState groundBlock, BlockState feetblock, TagKey<Block> tagIn) {
        if (groundBlock.isAir() && feetblock.isAir())
            return ;
        if (!groundBlock.is(tagIn) && !feetblock.is(tagIn)) {
            if (attribute.hasModifier(modifier.id()))
                attribute.removeModifier(modifier);
            return ;
        }
        if (!attribute.hasModifier(modifier.id()))
            attribute.addTransientModifier(modifier);
    }
}
