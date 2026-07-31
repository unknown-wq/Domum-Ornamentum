package com.ldtteam.domumornamentum.datagen;

import net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;

/**
 * The {@code fabric-datagen} entrypoint — the Fabric replacement for the NeoForge
 * {@code GatherDataEvent} handler that used to live in
 * {@code com.ldtteam.domumornamentum.event.handlers.ModBusEventHandler#dataGeneratorSetup}.
 *
 * <p>Skeleton handed over by agent A; owned by agent D from here on. The 60+ providers of the 26.1 tree
 * are registered on a {@code FabricDataGenerator.Pack} obtained from
 * {@code generator.createPack()}.</p>
 */
public class DomumOrnamentumDataGenerator implements DataGeneratorEntrypoint
{
    @Override
    public void onInitializeDataGenerator(final FabricDataGenerator generator)
    {
        // TODO(agent-D): providers registered here
    }
}
