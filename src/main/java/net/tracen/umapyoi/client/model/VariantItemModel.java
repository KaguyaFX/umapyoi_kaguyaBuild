package net.tracen.umapyoi.client.model;

import cn.mcmod_mmf.mmlib.client.model.DynamicItemBakedModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/** Selects a standalone model from the data on an item stack. */
public class VariantItemModel extends DynamicItemBakedModel {
    private final Function<ItemStack, ResourceLocation> lookup;

    /** The lookup returns the model location or null to keep the item's own model. */
    public VariantItemModel(BakedModel original, ModelBakery loader, Function<ItemStack, ResourceLocation> lookup) {
        super(original, loader);
        this.lookup = lookup;
    }

    /** Falls back to the item's own model when the variant is absent or missing. */
    @Override
    public BakedModel resolveModel(BakedModel original, ItemStack stack, @Nullable ClientLevel world,
                                   @Nullable LivingEntity entity, int seed) {
        ResourceLocation location = stack.isEmpty() ? null : lookup.apply(stack);
        if (location == null) return getOriginalModel();
        var manager = Minecraft.getInstance().getModelManager();
        BakedModel model = manager.getModel(ModelResourceLocation.standalone(location));
        return model == manager.getMissingModel() ? getOriginalModel() : model;
    }
}
