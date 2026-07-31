package com.ldtteam.domumornamentum.datagen.floatingcarpet;

import com.ldtteam.domumornamentum.block.ModBlocks;
import com.ldtteam.domumornamentum.block.decorative.FloatingCarpetBlock;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricRecipeProvider;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Port note: NeoForge's {@code Tags.Items.STRINGS} becomes Fabric's {@code ConventionalItemTags.STRINGS}; both
 * serialize to {@code #c:strings}, so the emitted JSON is unchanged.
 */
public class FloatingCarpetRecipeProvider extends FabricRecipeProvider {

    public FloatingCarpetRecipeProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registriesFuture) {
        super(output, registriesFuture);
    }

    @Override
    protected RecipeProvider createRecipeProvider(final HolderLookup.Provider registryLookup, final RecipeOutput exporter) {
        return new RecipeProvider(registryLookup, exporter) {
            @Override
            public void buildRecipes() {
                final Map<DyeColor, Block> wools = new HashMap<>();
                wools.put(DyeColor.WHITE, Blocks.WHITE_WOOL);
                wools.put(DyeColor.LIGHT_GRAY, Blocks.LIGHT_GRAY_WOOL);
                wools.put(DyeColor.GRAY, Blocks.GRAY_WOOL);
                wools.put(DyeColor.BLACK, Blocks.BLACK_WOOL);
                wools.put(DyeColor.BROWN, Blocks.BROWN_WOOL);
                wools.put(DyeColor.RED, Blocks.RED_WOOL);
                wools.put(DyeColor.ORANGE, Blocks.ORANGE_WOOL);
                wools.put(DyeColor.YELLOW, Blocks.YELLOW_WOOL);
                wools.put(DyeColor.LIME, Blocks.LIME_WOOL);
                wools.put(DyeColor.GREEN, Blocks.GREEN_WOOL);
                wools.put(DyeColor.CYAN, Blocks.CYAN_WOOL);
                wools.put(DyeColor.LIGHT_BLUE, Blocks.LIGHT_BLUE_WOOL);
                wools.put(DyeColor.BLUE, Blocks.BLUE_WOOL);
                wools.put(DyeColor.PURPLE, Blocks.PURPLE_WOOL);
                wools.put(DyeColor.MAGENTA, Blocks.MAGENTA_WOOL);
                wools.put(DyeColor.PINK, Blocks.PINK_WOOL);

                for (final FloatingCarpetBlock block : ModBlocks.getInstance().getFloatingCarpets()) {
                    final DyeColor color = block.getColor();
                    shapeless(RecipeCategory.DECORATIONS, block, 3)
                            .requires(wools.get(color), 2)
                            .requires(ConventionalItemTags.STRINGS)
                            .group("floating_carpets")
                            .unlockedBy("has_string", has(ConventionalItemTags.STRINGS))
                            .unlockedBy("has_wool", has(wools.get(color)))
                            .save(exporter);
                }
            }
        };
    }

    @NotNull
    @Override
    public String getName() {
        return "Floating Carpet Recipe Provider";
    }
}
