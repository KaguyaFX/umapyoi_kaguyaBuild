package net.tracen.umapyoi.events.handler;

import cn.mcmod_mmf.mmlib.client.model.BedrockModelResourceLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.block.entity.BlockEntityRegistry;
import net.tracen.umapyoi.client.ActionBarOverlay;
import net.tracen.umapyoi.client.RaceStart;
import net.tracen.umapyoi.client.StaminaOverlay;
import net.tracen.umapyoi.client.race.RaceEffectsOverlay;
import net.tracen.umapyoi.client.race.RacePhoneOverlay;
import net.tracen.umapyoi.client.race.RacePlate;
import net.tracen.umapyoi.client.race.RaceSlopeOverlay;
import net.tracen.umapyoi.client.race.RaceSubtitle;
import net.tracen.umapyoi.client.CareerOverlay;
import net.tracen.umapyoi.client.MotivationOverlay;
import net.tracen.umapyoi.client.SkillOverlay;
import net.tracen.umapyoi.client.key.SkillKeyMapping;
import net.tracen.umapyoi.client.model.VariantItemModel;
import net.tracen.umapyoi.client.renderer.*;
import net.tracen.umapyoi.client.renderer.blockentity.*;
import net.tracen.umapyoi.item.ItemRegistry;
import net.tracen.umapyoi.item.UmaCostumeItem;
import net.tracen.umapyoi.item.UmaRaceTicketItem;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.race.RaceEntities;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.SkillRarity;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import net.tracen.umapyoi.client.renderer.blockentity.CareerKeepsakeRenderer;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.tracen.umapyoi.client.renderer.CareerKeepsakeItemRenderer;

@EventBusSubscriber(value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public class ClientSetupEvents {

    @SubscribeEvent
    public static void setupClient(final FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            CuriosRendererRegistry.register(ItemRegistry.UMA_SOUL.get(), UmaSoulRenderer::new);
            CuriosRendererRegistry.register(ItemRegistry.TRAINNING_SUIT.get(), TrainningSuitRenderer::new);

            CuriosRendererRegistry.register(ItemRegistry.SUMMER_UNIFORM.get(),
                    UmaUniformRenderer.SummerUniformRenderer::new);
            CuriosRendererRegistry.register(ItemRegistry.WINTER_UNIFORM.get(),
                    UmaUniformRenderer.WinterUniformRenderer::new);
            CuriosRendererRegistry.register(ItemRegistry.WINTER_UNIFORM_PINK.get(),
                    UmaUniformRenderer.PinkWinterUniformRenderer::new);
            CuriosRendererRegistry.register(ItemRegistry.SWIMSUIT.get(),
                    SwimsuitRenderer::new);

            CuriosRendererRegistry.register(ItemRegistry.UMA_COSTUME.get(), UmaCostumeRenderer::new);
            
            BlockEntityRenderers.register(BlockEntityRegistry.THREE_GODDESS.get(), ThreeGoddessBlockRender::new);
            BlockEntityRenderers.register(BlockEntityRegistry.UMA_PEDESTAL.get(), UmaPedestalBlockRender::new);
            BlockEntityRenderers.register(BlockEntityRegistry.SUPPORT_ALBUM_PEDESTAL.get(),
            		SupportAlbumPedestalBlockRender::new);
            
            BlockEntityRenderers.register(BlockEntityRegistry.UMA_STATUES.get(), UmaStatuesBlockRender::new);
            BlockEntityRenderers.register(BlockEntityRegistry.CAREER_KEEPSAKE.get(), CareerKeepsakeRenderer::new);
            BlockEntityRenderers.register(BlockEntityRegistry.SILVER_UMA_PEDESTAL.get(), SilverUmaPedestalBlockRender::new);
            BlockEntityRenderers.register(BlockEntityRegistry.SILVER_SUPPORT_ALBUM_PEDESTAL.get(),
                    SilverSupportAlbumPedestalBlockRender::new);
            BlockEntityRenderers.register(BlockEntityRegistry.GATE.get(), GateRender::new);
        });
    }

    @SubscribeEvent
    public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(RaceEntities.RUNNER.get(), RunnerRenderer::new);
        event.registerEntityRenderer(RaceEntities.STARTING_STALL.get(), StartingStallRenderer::new);
    }

    /** An item's model folder and the name of each stack's variant within it. */
    private record Variant(DeferredItem<?> item, String folder, Function<ItemStack, ResourceLocation> lookup) {
        private static Variant suffixed(DeferredItem<?> item, Function<ItemStack, String> suffix) {
            ResourceLocation id = item.getId();
            return new Variant(item, "item/" + id.getPath(), stack -> {
                String value = suffix.apply(stack);
                return value == null ? null : id.withSuffix("_" + value);
            });
        }

        private ResourceLocation modelId(ResourceLocation name) {
            return name == null ? null : name.withPrefix(folder + "/");
        }
    }

    private static final List<Variant> VARIANTS = List.of(
            new Variant(ItemRegistry.UMA_COSTUME, "item/costume", UmaCostumeItem::getCostumeID),
            Variant.suffixed(ItemRegistry.UMA_RACE_TICKET, stack -> {
                var race = UmaRaceTicketItem.getRace(stack);
                if (race == null) return null;
                return race.texturePredicateOverride == null ? race.ranking.textureSuffix : race.texturePredicateOverride;
            }),
            Variant.suffixed(ItemRegistry.SUPPORT_CARD, stack -> {
                var rank = stack.get(DataComponentsTypeRegistry.GACHA_RANKING);
                return rank == null ? null : rank.ranking().name().toLowerCase(Locale.ROOT);
            }),
            Variant.suffixed(ItemRegistry.SKILL_BOOK, stack -> {
                var data = stack.get(DataComponentsTypeRegistry.DATA_LOCATION);
                if (data == null || !UmaSkillRegistry.REGISTRY.containsKey(data.name())) return null;
                var skill = UmaSkillRegistry.REGISTRY.get(data.name());
                if (skill.getRarity() == SkillRarity.WEAKEN) return "weaken"; // one picture, no bookmark
                return (skill.getType().name() + "_" + skill.getRarity().name()).toLowerCase(Locale.ROOT);
            })
    );

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        var resources = Minecraft.getInstance().getResourceManager();
        for (Variant variant : VARIANTS) {
            var files = FileToIdConverter.json("models/" + variant.folder());
            for (ResourceLocation file : files.listMatchingResources(resources).keySet()) {
                event.register(ModelResourceLocation.standalone(variant.modelId(files.fileToId(file))));
            }
        }
    }

    @SubscribeEvent
    public static void onBakedModel(ModelEvent.BakingCompleted event) {
        var bakery = event.getModelBakery();
        var models = bakery.getBakedTopLevelModels();
        for (Variant variant : VARIANTS) {
            var origin = ModelResourceLocation.inventory(variant.item().getId());
            var lookup = variant.lookup().andThen(variant::modelId);
            models.put(origin, new VariantItemModel(models.get(origin), bakery, lookup));
        }
    }

    @SubscribeEvent
    public static void resourceLoadingListener(final RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new BedrockModelResourceLoader("models/umapyoi"));
    }
    
    /** The career keepsake item draws its Umamusume's seated figure instead of a flat icon. */
    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private CareerKeepsakeItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null)
                    renderer = new CareerKeepsakeItemRenderer();
                return renderer;
            }
        }, ItemRegistry.CAREER_KEEPSAKE.get());
        // A Pony camera is held up to the eye with both hands while one looks through it.
        event.registerItem(new IClientItemExtensions() {
            @Override
            public net.minecraft.client.model.HumanoidModel.ArmPose getArmPose(net.minecraft.world.entity.LivingEntity entity,
                    net.minecraft.world.InteractionHand hand, net.minecraft.world.item.ItemStack stack) {
                return entity.isUsingItem() && entity.getUsedItemHand() == hand
                        ? net.minecraft.client.model.HumanoidModel.ArmPose.CROSSBOW_HOLD : null;
            }
        }, ItemRegistry.PONY_CAMERA.get(), ItemRegistry.PONY_TELEPHOTO_CAMERA.get());
    }

    @SubscribeEvent
    public static void registerKeyMapping(RegisterKeyMappingsEvent event) {
        event.register(SkillKeyMapping.KEY_USE_SKILL);
        event.register(SkillKeyMapping.KEY_FORMER_SKILL);
        event.register(SkillKeyMapping.KEY_LATTER_SKILL);
        event.register(SkillKeyMapping.KEY_CONFIGURE_GUI);
        event.register(SkillKeyMapping.KEY_CAREER_EVENTS);
        event.register(SkillKeyMapping.KEY_RACE_JOIN);
    }
    
    @SubscribeEvent
    public static void registerGuiLayer(RegisterGuiLayersEvent event) {
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "skill_overlay"), SkillOverlay.INSTANCE);
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "motivation_overlay"), MotivationOverlay.INSTANCE);
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "action_bar"), ActionBarOverlay.INSTANCE);
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "stamina_bar"), StaminaOverlay.INSTANCE);
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_effects"), RaceEffectsOverlay.INSTANCE);
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_slope"), RaceSlopeOverlay.INSTANCE);
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "career_calendar"), CareerOverlay.INSTANCE);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_phone"), RacePhoneOverlay.INSTANCE);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_start"), RaceStart.READOUT);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_plate"), RacePlate.INSTANCE);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_subtitle"), RaceSubtitle.INSTANCE);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_result_card"), net.tracen.umapyoi.client.race.RaceResultCard.INSTANCE);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_gate_card"), net.tracen.umapyoi.client.race.RaceGateCard.INSTANCE);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "career_banner"), net.tracen.umapyoi.client.race.RaceBanner.INSTANCE);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_call_fade"), net.tracen.umapyoi.client.race.RaceCallFade.INSTANCE);
        event.registerAboveAll(net.tracen.umapyoi.client.camera.PonyCameraClient.LAYER, net.tracen.umapyoi.client.camera.PonyCameraClient.VIEWFINDER);
    }

}
