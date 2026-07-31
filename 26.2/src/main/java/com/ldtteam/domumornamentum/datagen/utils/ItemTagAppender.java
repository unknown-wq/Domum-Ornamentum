package com.ldtteam.domumornamentum.datagen.utils;

import net.minecraft.data.tags.TagAppender;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;

/**
 * Item-side counterpart of {@link BlockTagAppender}.
 */
public final class ItemTagAppender {

    private final TagAppender<Item> delegate;

    public ItemTagAppender(final TagAppender<Item> delegate) {
        this.delegate = delegate;
    }

    public ItemTagAppender add(final ItemLike... items) {
        for (final ItemLike item : items) {
            this.delegate.add(item.asItem().builtInRegistryHolder().key());
        }
        return this;
    }

    @SafeVarargs
    public final ItemTagAppender addTags(final TagKey<Item>... tags) {
        for (final TagKey<Item> tag : tags) {
            this.delegate.addTag(tag);
        }
        return this;
    }

    public ItemTagAppender addTag(final TagKey<Item> tag) {
        this.delegate.addTag(tag);
        return this;
    }

    public TagAppender<Item> delegate() {
        return this.delegate;
    }
}
