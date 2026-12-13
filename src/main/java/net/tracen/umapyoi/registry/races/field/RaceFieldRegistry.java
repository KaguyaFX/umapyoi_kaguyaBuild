package net.tracen.umapyoi.registry.races.field;

import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.utils.Distance;

import java.util.HashMap;
import java.util.Set;
import java.util.function.Function;

public class RaceFieldRegistry {
    public static final ResourceLocation CONST_ADAPTIVE = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "adaptive");

    public static final ResourceKey<RaceField> HAKODATE = simpleRegister("hakodate", Set.of(Distance.SPRINT), Set.of(), Set.of()); //函馆
    public static final ResourceKey<RaceField> CHUKYO = registerLeftHanded("chukyo"); //中京
    public static final ResourceKey<RaceField> NIIGATA = registerLeftHanded("niigata"); //新潟
    public static final ResourceKey<RaceField> SAPPORO = simpleRegister("sapporo"); //札幌
    public static final ResourceKey<RaceField> KOKURA = simpleRegister("kokura"); //小倉
    public static final ResourceKey<RaceField> HANSHIN = simpleRegister("hanshin", Set.of(Distance.SPRINT, Distance.MILE), Set.of(), Set.of()); //阪神
    public static final ResourceKey<RaceField> NAKAYAMA = simpleRegister("nakayama", Set.of(Distance.MEDIUM), Set.of(Distance.SPRINT, Distance.MILE), Set.of()); //中山
    public static final ResourceKey<RaceField> TOKYO = registerLeftHanded("tokyo", Set.of(Distance.SPRINT, Distance.MILE, Distance.MEDIUM), Set.of(Distance.SPRINT, Distance.MILE), Set.of()); //东京
    public static final ResourceKey<RaceField> KYOTO = simpleRegister("kyoto", Set.of(Distance.MILE, Distance.MEDIUM), Set.of(Distance.SPRINT, Distance.MILE), Set.of()); //京都
    public static final ResourceKey<RaceField> FUKUSHIMA = simpleRegister("fukushima"); //福岛
    public static final ResourceKey<RaceField> KAWASAKI = registerLeftHanded("kawasaki"); //川崎
    public static final ResourceKey<RaceField> FUNABASHI = registerLeftHanded("funabashi"); //船桥
    public static final ResourceKey<RaceField> MORIOKA = registerLeftHanded("morioka"); //盛岡
    public static final ResourceKey<RaceField> OHI = simpleRegister("ohi"); //大井

    // Overseas (0.1.4). For now their races run on the same course as the Japanese ones; left-handed or not is all
    // that is set. Their distance sets stay empty, so adaptive races (URA Finals...) never pick them.
    public static final ResourceKey<RaceField> WARRNAMBOOL = registerLeftHanded("warrnambool"); //瓦南布尔（澳）
    public static final ResourceKey<RaceField> FLEMINGTON = registerLeftHanded("flemington"); //弗莱明顿（澳）
    public static final ResourceKey<RaceField> MOONEE_VALLEY = registerLeftHanded("moonee_valley"); //满利谷（澳）
    public static final ResourceKey<RaceField> BELMONT_PARK = registerLeftHanded("belmont_park"); //贝尔蒙特（美）
    public static final ResourceKey<RaceField> CHURCHILL_DOWNS = registerLeftHanded("churchill_downs"); //丘吉尔园（美）
    public static final ResourceKey<RaceField> SANTA_ANITA = registerLeftHanded("santa_anita"); //圣安妮塔（美）
    public static final ResourceKey<RaceField> DEAUVILLE = registerLeftHanded("deauville"); //多维尔（法）
    public static final ResourceKey<RaceField> LONGCHAMP = simpleRegister("longchamp"); //隆尚（法）
    public static final ResourceKey<RaceField> CHANTILLY = simpleRegister("chantilly"); //尚蒂伊（法）
    public static final ResourceKey<RaceField> NULLUM = simpleRegister("nullum"); //魯姆：沒有賽場檔的體育場（新賽道系統的起點）

    private static HashMap<ResourceKey<RaceField>, Function<ResourceLocation, RaceField>> forDataGenMap;

    public static ResourceKey<RaceField> simpleRegister(String name) {
        return simpleRegister(name, Set.of(), Set.of(), Set.of());
    }

    public static ResourceKey<RaceField> simpleRegister(String name, Set<Distance> turf, Set<Distance> dirt, Set<Distance> synthetic){
        return register(name, turf, dirt, synthetic, false);
    }

    public static ResourceKey<RaceField> registerLeftHanded(String name) {
        return registerLeftHanded(name, Set.of(), Set.of(), Set.of());
    }

    public static ResourceKey<RaceField> registerLeftHanded(String name, Set<Distance> turf, Set<Distance> dirt, Set<Distance> synthetic) {
        return register(name, turf, dirt, synthetic, true);
    }

    private static ResourceKey<RaceField> register(String name, Set<Distance> turf, Set<Distance> dirt, Set<Distance> synthetic, boolean leftHanded) {
        ResourceLocation rLoc = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, name);
        ResourceKey<RaceField> rKey = ResourceKey.create(RaceField.REGISTRY_KEY, rLoc);
        if (forDataGenMap == null) forDataGenMap = new HashMap<>();
        forDataGenMap.put(rKey, (id) -> new RaceField(id, turf, dirt, synthetic, leftHanded));
        return rKey;
    }

    public static void registerAll(BootstrapContext<RaceField> bootstep) {
        forDataGenMap.forEach((rKey, rFun) ->
                bootstep.register(rKey, rFun.apply(rKey.location())));
    }
}
