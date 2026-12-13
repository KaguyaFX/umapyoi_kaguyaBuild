package net.tracen.umapyoi;

import com.mojang.logging.LogUtils;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.tracen.umapyoi.advancements.trigger.TriggerRegistry;
import net.tracen.umapyoi.block.BlockRegistry;
import net.tracen.umapyoi.block.entity.BlockEntityRegistry;
import net.tracen.umapyoi.career.CareerAttachments;
import net.tracen.umapyoi.command.CommandRegistry;
import net.tracen.umapyoi.container.ContainerRegistry;
import net.tracen.umapyoi.data.loot.GLMRegistry;
import net.tracen.umapyoi.effect.MobEffectRegistry;
import net.tracen.umapyoi.item.ItemRegistry;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.loot.LootFunctionRegistry;
import net.tracen.umapyoi.race.RaceEntities;
import net.tracen.umapyoi.registry.*;
import net.tracen.umapyoi.villager.VillageRegistry;

import org.slf4j.Logger;

@Mod(Umapyoi.MODID)
public class Umapyoi {
    public static final String MODID = "umapyoi";
    private static final Logger LOGGER = LogUtils.getLogger();

    public static Item.Properties defaultItemProperties() {
        return new Item.Properties();
    }

    public Umapyoi(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(this::setup);
        UmapyoiCreativeGroup.CREATIVE_MODE_TABS.register(modEventBus);
        net.tracen.umapyoi.recipe.IngredientRegistry.INGREDIENTS.register(modEventBus);
        net.tracen.umapyoi.recipe.RecipeSerializerRegistry.RECIPE_SERIALIZER.register(modEventBus);
        TrainingSupportRegistry.SUPPORTS.register(modEventBus);
        UmaSkillRegistry.SKILLS.register(modEventBus);
        UmaFactorRegistry.FACTORS.register(modEventBus);
        UmapyoiAttributesRegistry.ATTRIBUTES.register(modEventBus);
        MobEffectRegistry.EFFECTS.register(modEventBus);
        BlockRegistry.BLOCKS.register(modEventBus);
        BlockEntityRegistry.BLOCK_ENTITIES.register(modEventBus);
        RaceEntities.ENTITY_TYPES.register(modEventBus);
        net.tracen.umapyoi.race.terrain.RaceTerrainRegistry.CHUNK_GENERATORS.register(modEventBus);
        ItemRegistry.ITEMS.register(modEventBus);
        ContainerRegistry.CONTAINER_TYPES.register(modEventBus);
        LootFunctionRegistry.LOOT_FUNCTION_TYPES.register(modEventBus);
        VillageRegistry.POI_TYPES.register(modEventBus);
        VillageRegistry.PROFESSIONS.register(modEventBus);
        CommandRegistry.ARGUMENT_TYPES.register(modEventBus);
        TriggerRegistry.TRIGGERS.register(modEventBus);
        DataComponentsTypeRegistry.DATA_COMPONENTS.register(modEventBus);
        CareerAttachments.ATTACHMENT_TYPES.register(modEventBus);
        SoundRegistry.SOUNDS.register(modEventBus);
        GLMRegistry.GLM.register(modEventBus);
        modEventBus.addListener(EventPriority.HIGHEST, this::onEntityAttributeModification);
        modContainer.registerConfig(ModConfig.Type.COMMON, UmapyoiConfig.COMMON_CONFIG);
        modEventBus.addListener(net.neoforged.fml.event.config.ModConfigEvent.Loading.class, UmapyoiConfig::migrate);
        modEventBus.addListener(net.neoforged.fml.event.config.ModConfigEvent.Reloading.class, UmapyoiConfig::migrate);
        modContainer.registerConfig(ModConfig.Type.CLIENT, UmapyoiConfig.CLIENT_CONFIG);
    }

    private void setup(final FMLCommonSetupEvent event) {
        VillageRegistry.registerHeroOfTheVillage(event);
    }

    private void onEntityAttributeModification(final EntityAttributeModificationEvent event) {
        event.add(EntityType.PLAYER, UmapyoiAttributesRegistry.SPRINT_SPEED);
    }

    public static Logger getLogger() {
        return LOGGER;
    }
}
