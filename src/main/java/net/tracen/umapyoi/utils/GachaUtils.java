package net.tracen.umapyoi.utils;

import net.tracen.umapyoi.UmapyoiConfig;

public class GachaUtils {
    /** Whether this Umamusume or support card is in the draws, the selection lectern and race fields ({@code pool_namespaces}). */
    public static boolean inPool(net.minecraft.resources.ResourceLocation id) {
        return UmapyoiConfig.POOL_NAMESPACES.get().contains(id.getNamespace());
    }

    public static boolean checkGachaConfig() {
        return (UmapyoiConfig.GACHA_PROBABILITY_R.get() 
                + UmapyoiConfig.GACHA_PROBABILITY_SR.get() 
                + UmapyoiConfig.GACHA_PROBABILITY_SSR.get()) == UmapyoiConfig.GACHA_PROBABILITY_SUM.get();
    }
    
}
