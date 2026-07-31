package com.ldtteam.domumornamentum.recipe;

import com.ldtteam.domumornamentum.recipe.architectscutter.ArchitectsCutterRecipe;
import com.ldtteam.domumornamentum.util.Constants;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;

import java.util.function.Supplier;

public class ModRecipeSerializers
{
    public static Supplier<RecipeSerializer<ArchitectsCutterRecipe>> ARCHITECTS_CUTTER =
        register("architects_cutter", new RecipeSerializer<>(ArchitectsCutterRecipe.CODEC, ArchitectsCutterRecipe.STREAM_CODEC));

    /**
     * Class-load hook — registration happens eagerly in the static initialiser above (contract C1).
     */
    public static void init()
    {
    }

    private static <T extends Recipe<?>> Supplier<RecipeSerializer<T>> register(final String name, final RecipeSerializer<T> serializer)
    {
        final RecipeSerializer<T> value = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, Constants.resLocDO(name), serializer);
        return () -> value;
    }

    private ModRecipeSerializers()
    {
        throw new IllegalStateException("Can not instantiate an instance of: ModRecipeSerializers. This is a utility class");
    }
}
