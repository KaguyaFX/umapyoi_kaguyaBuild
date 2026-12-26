package net.tracen.umapyoi.item.data;

import java.util.List;

import com.mojang.serialization.Codec;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.career.CareerState;
import net.tracen.umapyoi.career.UmaCareerData;
import net.tracen.umapyoi.trait.UmaTraits;
import net.tracen.umapyoi.registry.factors.FactorData;
import net.tracen.umapyoi.registry.factors.LineageParent;
import net.tracen.umapyoi.registry.races.UmaRaceHistory;
import net.tracen.umapyoi.registry.skills.CustomSkill;
import net.tracen.umapyoi.registry.umadata.*;
import net.tracen.umapyoi.career.event.CareerEventData;
import net.tracen.umapyoi.race.CustomRace;

public class DataComponentsTypeRegistry {
	public static final DeferredRegister.DataComponents DATA_COMPONENTS = DeferredRegister
			.createDataComponents(Registries.DATA_COMPONENT_TYPE, Umapyoi.MODID);
	
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<DataLocation>> DATA_LOCATION = 
		DATA_COMPONENTS.registerComponentType("data_location", 
				builder -> builder
		        .persistent(DataLocation.CODEC)
		        .networkSynchronized(DataLocation.STREAM)
	);
	
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<GachaRankingData>> GACHA_RANKING = 
		DATA_COMPONENTS.registerComponentType("ranking", 
				builder -> builder
		        .persistent(GachaRankingData.CODEC)
		        .networkSynchronized(GachaRankingData.STREAM)
	);
	
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<UmaDataBasicStatus>> UMADATA_BASIC_STATUS = 
		DATA_COMPONENTS.registerComponentType("umadata_basic_status", 
				builder -> builder
		        .persistent(UmaDataBasicStatus.CODEC)
		        .networkSynchronized(UmaDataBasicStatus.STREAM)
	);
	
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<UmaDataBasicStatus>> UMADATA_MAX_BASIC_STATUS = 
		DATA_COMPONENTS.registerComponentType("umadata_max_basic_status", 
				builder -> builder
		        .persistent(UmaDataBasicStatus.CODEC)
		        .networkSynchronized(UmaDataBasicStatus.STREAM)
	);
	
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<UmaDataBasicStatus>> UMADATA_STATUS_RATE = 
			DATA_COMPONENTS.registerComponentType("umadata_status_rate", 
					builder -> builder
			        .persistent(UmaDataBasicStatus.CODEC)
			        .networkSynchronized(UmaDataBasicStatus.STREAM)
		);
	
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<UmaDataExtraStatus>> UMADATA_EXTRA_STATUS = 
		DATA_COMPONENTS.registerComponentType("umadata_extra_status", 
				builder -> builder
		        .persistent(UmaDataExtraStatus.CODEC)
		        .networkSynchronized(UmaDataExtraStatus.STREAM)
	);
	
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<CustomSkill>> CUSTOM_SKILL =
			DATA_COMPONENTS.registerComponentType("custom_skill",
					builder -> builder.persistent(CustomSkill.CODEC).networkSynchronized(CustomSkill.STREAM));

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<UmaDataSkills>> UMADATA_SKILLS = 
		DATA_COMPONENTS.registerComponentType("umadata_skills", 
				builder -> builder
		        .persistent(UmaDataSkills.CODEC)
		        .networkSynchronized(UmaDataSkills.STREAM)
	);
	
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<UmaDataTraining>> UMADATA_TRAINING =
		DATA_COMPONENTS.registerComponentType("umadata_training", 
				builder -> builder
		        .persistent(UmaDataTraining.CODEC)
		        .networkSynchronized(UmaDataTraining.STREAM)
	);

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<UmaDataAptitude>> UMADATA_APTITUDE =
		DATA_COMPONENTS.registerComponentType("umadata_aptitude",
			builder -> builder
				.persistent(UmaDataAptitude.CODEC)
				.networkSynchronized(UmaDataAptitude.STREAM));

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<FactorData>>> FACTOR_DATA = 
		DATA_COMPONENTS.registerComponentType("factor_data", 
				builder -> builder
		        .persistent(FactorData.CODEC.listOf())
		        .networkSynchronized(FactorData.STREAM.apply(ByteBufCodecs.list()))
	);

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> COLORED_PICKS =
			DATA_COMPONENTS.registerComponentType("colored_picks",
					builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.INT));

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> RETIRE_SEED =
			DATA_COMPONENTS.registerComponentType("retire_seed",
					builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.INT));

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> RACE_MEETING =
			DATA_COMPONENTS.registerComponentType("race_meeting",
					builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.INT));

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CUP_RUN =
			DATA_COMPONENTS.registerComponentType("cup_run",
					builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.INT));

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<LineageParent>>> LINEAGE =
			DATA_COMPONENTS.registerComponentType("lineage",
					builder -> builder.persistent(LineageParent.CODEC.listOf(0, 2))
							.networkSynchronized(LineageParent.STREAM.apply(ByteBufCodecs.list(2))));

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<UmaRaceHistory>> UMA_RACE_HISTORY =
		DATA_COMPONENTS.registerComponentType("uma_race_history",
				builder -> builder
				.persistent(UmaRaceHistory.CODEC)
				.networkSynchronized(UmaRaceHistory.STREAM)
		);

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> COSMETIC_DATA =
			DATA_COMPONENTS.registerComponentType("cosmetic",
					builder -> builder
							.persistent(ResourceLocation.CODEC)
							.networkSynchronized(ResourceLocation.STREAM_CODEC)
			);

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> RACE_DATA =
			DATA_COMPONENTS.registerComponentType("race",
					builder -> builder.persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC));

	/** Training route of a soul (three-year career). Absent = already decided (old souls). */
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<CareerState>> CAREER_STATE =
			DATA_COMPONENTS.registerComponentType("career_state",
					builder -> builder.persistent(CareerState.CODEC).networkSynchronized(CareerState.STREAM));

	/**
	 * Races the soul has won for real: in a race meeting, and a Major Match only in one's own. Only these
	 * count as having run a race another one asks for first; the terminal's quick race never adds to it.
	 */
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<ResourceLocation>>> RACES_PASSED =
			DATA_COMPONENTS.registerComponentType("races_passed",
					builder -> builder.persistent(ResourceLocation.CODEC.listOf())
							.networkSynchronized(ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list())));

	/** On a custom race ticket (EX): what the race is like. */
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<CustomRace>> CUSTOM_RACE =
			DATA_COMPONENTS.registerComponentType("custom_race",
					builder -> builder.persistent(CustomRace.CODEC).networkSynchronized(CustomRace.STREAM_CODEC));

	/** Uma traits, personality traits and food preferences of a soul (all may be empty). */
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<UmaTraits>> UMA_TRAITS =
			DATA_COMPONENTS.registerComponentType("uma_traits",
					builder -> builder.persistent(UmaTraits.CODEC).networkSynchronized(UmaTraits.STREAM));

	/** Basic skill picked in the self-training terminal, learned when the career starts. */
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> CAREER_SKILL =
			DATA_COMPONENTS.registerComponentType("career_skill",
					builder -> builder.persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC));

	/** The career's event table and the events in progress. */
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<CareerEventData>> CAREER_EVENTS =
			DATA_COMPONENTS.registerComponentType("career_events",
					builder -> builder.persistent(CareerEventData.CODEC).networkSynchronized(CareerEventData.STREAM));

	/** Biomes this soul has already been to, for the Curious Uma trait. */
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<ResourceLocation>>> VISITED_BIOMES =
			DATA_COMPONENTS.registerComponentType("visited_biomes",
					builder -> builder.persistent(ResourceLocation.CODEC.listOf())
							.networkSynchronized(ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list())));

	/** Three-year career progress, present once a career has started. */
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<UmaCareerData>> CAREER_DATA =
			DATA_COMPONENTS.registerComponentType("career_data",
					builder -> builder.persistent(UmaCareerData.CODEC).networkSynchronized(UmaCareerData.STREAM));
}
