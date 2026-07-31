package com.ldtteam.domumornamentum.datagen.trapdoor.fancy;

import com.ldtteam.domumornamentum.block.ModBlocks;
import com.ldtteam.domumornamentum.block.decorative.FancyTrapdoorBlock;
import com.ldtteam.domumornamentum.block.types.FancyTrapdoorType;
import com.ldtteam.domumornamentum.datagen.MateriallyTexturedModelBuilder;
import com.ldtteam.domumornamentum.datagen.utils.IBlockStateSubProvider;
import com.ldtteam.domumornamentum.datagen.utils.ModelCollector;
import com.ldtteam.domumornamentum.util.Constants;
import net.minecraft.client.data.models.blockstates.ConditionBuilder;
import net.minecraft.client.data.models.blockstates.MultiPartGenerator;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.properties.Half;
import org.jetbrains.annotations.NotNull;

import static net.minecraft.world.level.block.TrapDoorBlock.HALF;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;

public class FancyTrapdoorsBlockStateProvider implements IBlockStateSubProvider
{
    @Override
    public void generate(final ModelCollector models) {
        createBlockstateFile(models, ModBlocks.getInstance().getFancyTrapdoor());
    }

    private void createBlockstateFile(final ModelCollector models, final FancyTrapdoorBlock trapdoor)
    {
        final MultiPartGenerator builder = models.multiPart(trapdoor);
        for (final Direction facingValue : HORIZONTAL_FACING.getPossibleValues())
        {
            for (final FancyTrapdoorType typeValue : FancyTrapdoorBlock.TYPE.getPossibleValues())
            {
                for (final Half halfValue : HALF.getPossibleValues())
                {
                    for (final boolean openValue : OPEN.getPossibleValues())
                    {
                        final Identifier model = models.materiallyTextured(
                                "block/trapdoor/fancy/trapdoor_" + typeValue.getSerializedName(),
                                ModelCollector.modLoc("block/trapdoor/fancy/trapdoor_" + typeValue.getSerializedName() + "_spec"));

                        builder.with(
                                new ConditionBuilder()
                                        .term(HORIZONTAL_FACING, facingValue)
                                        .term(FancyTrapdoorBlock.TYPE, typeValue)
                                        .term(HALF, halfValue)
                                        .term(OPEN, openValue),
                                ModelCollector.variant(model,
                                        getXFromOpenAndHalf(openValue, halfValue),
                                        getYFromFacing(facingValue) + getYFromOpenAndHalf(openValue, halfValue),
                                        true));
                    }
                }
            }
        }

        models.blockState(builder);

        final String name = ModelCollector.registryPath(trapdoor);

        final MateriallyTexturedModelBuilder spec = MateriallyTexturedModelBuilder
                .withParent(ModelCollector.mcLoc("block/thin_block"))
                .defaultItemTransforms();
        final FancyTrapdoorType[] values = FancyTrapdoorType.values();
        for (int i = 0; i < values.length; i++) {
            spec.override(Constants.TRAPDOOR_MODEL_OVERRIDE, i,
                    ModelCollector.modLoc("block/trapdoor/fancy/trapdoor_" + values[i].getSerializedName() + "_spec"));
        }
        final Identifier specModel = models.itemModel(name + "_spec", spec.build());

        models.itemModel(trapdoor, name,
                MateriallyTexturedModelBuilder.withParent(specModel)
                        .customLoader()
                        .defaultItemTransforms()
                        .build());
    }

    private int getYFromFacing(final Direction facing)
    {
        return switch (facing)
                 {
                     default -> 0;
                     case SOUTH -> 180;
                     case WEST -> 270;
                     case EAST -> 90;
                 };
    }

    private int getYFromOpenAndHalf(final boolean open, final Half half) {
        if (!open) {
            return half == Half.TOP ? 0 : 180;
        }

        return half == Half.TOP ? 180 : 0;
    }

    private int getXFromOpenAndHalf(final boolean open, final Half half)
    {
        if (!open)
        {
            return half == Half.TOP ? 180 : 0;
        }

        return half == Half.TOP ? -90 : 90;
    }

    @NotNull
    @Override
    public String getName()
    {
        return "FancyTrapdoors BlockStates Provider";
    }
}
