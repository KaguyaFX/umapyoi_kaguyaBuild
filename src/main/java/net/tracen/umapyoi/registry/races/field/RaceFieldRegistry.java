package net.tracen.umapyoi.registry.races.field;

import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.Umapyoi;

import java.util.HashMap;
import java.util.Set;
import java.util.function.Function;

public class RaceFieldRegistry {
    public static final ResourceLocation CONST_ADAPTIVE = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "adaptive");

    public static final ResourceKey<RaceField> HAKODATE = adaptiveHost("hakodate", false); //函馆
    public static final ResourceKey<RaceField> CHUKYO = registerLeftHanded("chukyo"); //中京
    public static final ResourceKey<RaceField> NIIGATA = registerLeftHanded("niigata"); //新潟
    public static final ResourceKey<RaceField> SAPPORO = simpleRegister("sapporo"); //札幌
    public static final ResourceKey<RaceField> KOKURA = simpleRegister("kokura"); //小倉
    public static final ResourceKey<RaceField> HANSHIN = adaptiveHost("hanshin", false); //阪神
    public static final ResourceKey<RaceField> NAKAYAMA = adaptiveHost("nakayama", false); //中山
    public static final ResourceKey<RaceField> TOKYO = adaptiveHost("tokyo", true); //东京
    public static final ResourceKey<RaceField> KYOTO = adaptiveHost("kyoto", false); //京都
    public static final ResourceKey<RaceField> FUKUSHIMA = simpleRegister("fukushima"); //福岛
    public static final ResourceKey<RaceField> KAWASAKI = registerLeftHanded("kawasaki"); //川崎
    public static final ResourceKey<RaceField> FUNABASHI = registerLeftHanded("funabashi"); //船桥
    public static final ResourceKey<RaceField> MORIOKA = registerLeftHanded("morioka"); //盛岡
    public static final ResourceKey<RaceField> OHI = simpleRegister("ohi"); //大井

    public static final ResourceKey<RaceField> WARRNAMBOOL = register("warrnambool", true, "au", false); //瓦南布尔（澳）
    public static final ResourceKey<RaceField> FLEMINGTON = register("flemington", true, "au", false); //弗莱明顿（澳）
    public static final ResourceKey<RaceField> MOONEE_VALLEY = register("moonee_valley", true, "au", false); //满利谷（澳）
    public static final ResourceKey<RaceField> BELMONT_PARK = register("belmont_park", true, "us", false); //贝尔蒙特（美）
    public static final ResourceKey<RaceField> CHURCHILL_DOWNS = register("churchill_downs", true, "us", false); //丘吉尔园（美）
    public static final ResourceKey<RaceField> SANTA_ANITA = register("santa_anita", true, "us", false); //圣安妮塔（美）
    public static final ResourceKey<RaceField> DEAUVILLE = register("deauville", true, "fr", false); //多维尔（法）
    public static final ResourceKey<RaceField> LONGCHAMP = register("longchamp", false, "fr", false); //隆尚（法）
    public static final ResourceKey<RaceField> CHANTILLY = register("chantilly", false, "fr", false); //尚蒂伊（法）
    public static final ResourceKey<RaceField> NULLUM = simpleRegister("nullum"); //魯姆：沒有賽場檔的體育場（新賽道系統的起點）

    private static HashMap<ResourceKey<RaceField>, Function<ResourceLocation, RaceField>> forDataGenMap;

    public static ResourceKey<RaceField> simpleRegister(String name) {
        return register(name, false, RaceField.DEFAULT_COUNTRY, false);
    }

    /** A racecourse where adaptive races (URA Finals) may be held. */
    public static ResourceKey<RaceField> adaptiveHost(String name, boolean leftHanded) {
        return register(name, leftHanded, RaceField.DEFAULT_COUNTRY, true);
    }

    public static ResourceKey<RaceField> registerLeftHanded(String name) {
        return register(name, true, RaceField.DEFAULT_COUNTRY, false);
    }

    private static ResourceKey<RaceField> register(String name, boolean leftHanded, String country, boolean hostsAdaptive) {
        ResourceLocation rLoc = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, name);
        ResourceKey<RaceField> rKey = ResourceKey.create(RaceField.REGISTRY_KEY, rLoc);
        if (forDataGenMap == null) forDataGenMap = new HashMap<>();
        forDataGenMap.put(rKey, (id) -> new RaceField(id, Set.of(), Set.of(), Set.of(), leftHanded, country, hostsAdaptive));
        return rKey;
    }

    public static void registerAll(BootstrapContext<RaceField> bootstep) {
        forDataGenMap.forEach((rKey, rFun) ->
                bootstep.register(rKey, rFun.apply(rKey.location())));
    }
}
