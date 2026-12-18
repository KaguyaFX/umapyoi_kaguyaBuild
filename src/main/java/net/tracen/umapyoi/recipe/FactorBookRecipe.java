package net.tracen.umapyoi.recipe;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;

public class FactorBookRecipe extends ShapedRecipe {
    public static final RecipeSerializer<FactorBookRecipe> SERIALIZER = new RecipeSerializer<>() {
        @Override
        public MapCodec<FactorBookRecipe> codec() {
            return SHAPED_RECIPE.codec().xmap(FactorBookRecipe::new, recipe -> recipe);
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, FactorBookRecipe> streamCodec() {
            return SHAPED_RECIPE.streamCodec().map(FactorBookRecipe::new, recipe -> recipe);
        }
    };

    public FactorBookRecipe(ShapedRecipe recipe) {
        super(recipe.getGroup(), recipe.category(), recipe.pattern, recipe.getResultItem(RegistryAccess.EMPTY),
                recipe.showNotification());
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = super.getRemainingItems(input);
        for (int i = 0; i < input.size(); i++)
            if (input.getItem(i).is(Items.POTION))
                remaining.set(i, new ItemStack(Items.GLASS_BOTTLE));
        return remaining;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }
}
