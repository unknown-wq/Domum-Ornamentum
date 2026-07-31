package com.ldtteam.domumornamentum.datagen.utils;

import net.minecraft.data.tags.TagAppender;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/**
 * Keeps the NeoForge {@code TagsProvider.TagAppender} call shape ({@code add(Block...)}, {@code addTags(TagKey...)})
 * alive on top of the 26.2 appender.
 *
 * <p>Port note (26.2): {@code TagAppender#add} takes a {@link net.minecraft.resources.ResourceKey} now, not the value
 * itself — 26.2 split id storage out of the objects ({@code BlockIds} / {@code ItemIds} / {@code BlockItemId}). The
 * key of an arbitrary block is reached through {@code block.builtInRegistryHolder().key()}. Confirmed in
 * {@code /opt/mc-src/net/minecraft/data/tags/TagAppender.java:12} and in
 * {@code /workspace/desolation/src/main/java/raltsmc/desolation/data/DesolationBlockTagProvider.java:21}.</p>
 */
public final class BlockTagAppender {

    private final TagAppender<Block> delegate;

    public BlockTagAppender(final TagAppender<Block> delegate) {
        this.delegate = delegate;
    }

    public BlockTagAppender add(final Block... blocks) {
        for (final Block block : blocks) {
            this.delegate.add(block.builtInRegistryHolder().key());
        }
        return this;
    }

    @SafeVarargs
    public final BlockTagAppender addTags(final TagKey<Block>... tags) {
        for (final TagKey<Block> tag : tags) {
            this.delegate.addTag(tag);
        }
        return this;
    }

    public BlockTagAppender addTag(final TagKey<Block> tag) {
        this.delegate.addTag(tag);
        return this;
    }

    public BlockTagAppender addOptional(final Block block) {
        this.delegate.addOptional(block.builtInRegistryHolder().key());
        return this;
    }

    public TagAppender<Block> delegate() {
        return this.delegate;
    }
}
