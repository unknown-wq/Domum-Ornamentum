package com.ldtteam.domumornamentum.client.model.baked;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.ldtteam.domumornamentum.client.model.data.MaterialTextureData;
import com.ldtteam.domumornamentum.client.model.utils.ModelSpriteQuadTransformerData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Resolves a {@link MaterialTextureData} into "sprite name to replacement sprite" lookups.
 *
 * <h2>What replaced what</h2>
 * The NeoForge version of this class built a whole new {@code BakedModel} per (material set, render type)
 * pair with {@code SimpleBakedModel.Builder}, re-adding every quad. None of that survives in 26.2:
 * <ul>
 *   <li>{@code BakedModel} does not exist. The block-side model interface is
 *       {@code net.minecraft.client.renderer.block.dispatch.BlockStateModel}, which exposes
 *       {@code collectParts(RandomSource, List&lt;BlockStateModelPart&gt;)} rather than {@code getQuads}.</li>
 *   <li>{@code SimpleBakedModel.Builder} is gone; the closest thing is
 *       {@code net.minecraft.client.resources.model.SimpleModelWrapper}, a {@code record} over a baked
 *       {@code QuadCollection}, which can only be produced at bake time.</li>
 *   <li>{@code ChunkRenderTypeSet} is gone. Every quad now carries its own
 *       {@code ChunkSectionLayer} inside {@code BakedQuad.MaterialInfo}, so there is no reason to build one
 *       model per render type any more.</li>
 * </ul>
 * So instead of rebuilding models we resolve, once per material set, the replacement sprite for every
 * component and every face, and re-emit the parent model's quads through the Fabric {@code QuadEmitter}
 * at render time (see {@link MateriallyTexturedBakedModel}).
 */
public class RetexturedBakedModelBuilder
{
    private static final RandomSource RANDOM = RandomSource.createThreadSafe();

    /** 6 directions plus the "no cull face" bucket. */
    private static final int FACE_SLOTS = Direction.values().length + 1;
    private static final int NULL_FACE_SLOT = Direction.values().length;

    private static final Cache<MaterialTextureData, RetexturedBakedModelBuilder> CACHE = CacheBuilder.newBuilder()
      .expireAfterAccess(2, TimeUnit.MINUTES)
      .concurrencyLevel(4)
      .maximumSize(10000)
      .build();

    /**
     * The model set the cache entries were resolved against. Baked models are thrown away and rebuilt on
     * every resource reload, so cached sprites from a previous atlas would point at freed texture regions.
     */
    private static volatile @Nullable BlockStateModelSet cachedAgainst = null;

    /**
     * Resolves (and caches) the replacement table for one material set.
     */
    public static RetexturedBakedModelBuilder resolve(final MaterialTextureData textureData)
    {
        final BlockStateModelSet modelSet = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        if (cachedAgainst != modelSet)
        {
            CACHE.invalidateAll();
            cachedAgainst = modelSet;
        }

        try
        {
            return CACHE.get(textureData, () -> new RetexturedBakedModelBuilder(textureData, modelSet));
        }
        catch (final Exception exception)
        {
            return new RetexturedBakedModelBuilder(MaterialTextureData.EMPTY, modelSet);
        }
    }

    private final Map<Identifier, ReplacementModelData> retexturingMaps = new HashMap<>();
    private final boolean containsTranslucent;
    private final boolean containsAnimated;

    private RetexturedBakedModelBuilder(final MaterialTextureData textureData, final BlockStateModelSet modelSet)
    {
        boolean translucent = false;
        boolean animated = false;

        for (final Map.Entry<Identifier, Block> entry : textureData.getTexturedComponents().entrySet())
        {
            final Block target = entry.getValue();
            if (target == null)
            {
                continue;
            }

            final ReplacementModelData replacement = resolveReplacement(target.defaultBlockState(), modelSet);
            if (replacement == null)
            {
                continue;
            }

            this.retexturingMaps.put(entry.getKey(), replacement);
            translucent |= replacement.translucent();
            animated |= replacement.animated();
        }

        this.containsTranslucent = translucent;
        this.containsAnimated = animated;
    }

    public boolean isEmpty()
    {
        return this.retexturingMaps.isEmpty();
    }

    /**
     * Extra {@code BakedQuad.MaterialFlags} contributed by the replacement materials. The renderer uses these
     * to decide up front whether a block can produce translucent or animated geometry; forgetting them makes
     * glass-textured blocks silently disappear from the translucent pass.
     */
    public int extraMaterialFlags()
    {
        int flags = 0;
        if (this.containsTranslucent)
        {
            flags |= BakedQuad.FLAG_TRANSLUCENT;
        }
        if (this.containsAnimated)
        {
            flags |= BakedQuad.FLAG_ANIMATED;
        }
        return flags;
    }

    /**
     * @param spriteName the sprite the source quad is currently using
     * @param cullFace   the cull face bucket the quad was collected from, may be {@code null}
     * @param quadFace   the quad's own facing, used as a fallback when the replacement model culls
     *                   differently than the source model does
     * @return the replacement, or {@code null} when this sprite is not a material placeholder
     */
    public @Nullable ModelSpriteQuadTransformerData lookup(
      final Identifier spriteName, final @Nullable Direction cullFace, final @Nullable Direction quadFace)
    {
        final ReplacementModelData replacement = this.retexturingMaps.get(spriteName);
        if (replacement == null)
        {
            return null;
        }

        Material.Baked material = replacement.materialFor(cullFace);
        if (material == null)
        {
            material = replacement.materialFor(quadFace);
        }
        if (material == null)
        {
            material = replacement.fallback();
        }
        if (material == null)
        {
            return null;
        }

        return new ModelSpriteQuadTransformerData(material, replacement.state());
    }

    /**
     * Walks the replacement block's baked model and remembers one sprite per face bucket.
     */
    private static @Nullable ReplacementModelData resolveReplacement(final BlockState state, final BlockStateModelSet modelSet)
    {
        final BlockStateModel model = modelSet.get(state);
        if (model == null)
        {
            return null;
        }

        final List<BlockStateModelPart> parts = new ArrayList<>();
        synchronized (RANDOM)
        {
            RANDOM.setSeed(42L);
            model.collectParts(RANDOM, parts);
        }

        final Material.Baked[] perFace = new Material.Baked[FACE_SLOTS];
        Material.Baked fallback = null;
        boolean translucent = false;
        boolean animated = false;

        for (final BlockStateModelPart part : parts)
        {
            for (int slot = 0; slot < FACE_SLOTS; slot++)
            {
                final Direction face = slot == NULL_FACE_SLOT ? null : Direction.from3DDataValue(slot);
                final List<BakedQuad> quads = part.getQuads(face);
                if (quads.isEmpty())
                {
                    continue;
                }

                final BakedQuad.MaterialInfo info = quads.getFirst().materialInfo();
                final Material.Baked material = new Material.Baked(info.sprite(), info.layer().translucent());

                translucent |= info.layer().translucent();
                animated |= info.sprite().contents().isAnimated();

                if (perFace[slot] == null)
                {
                    perFace[slot] = material;
                }
                if (fallback == null)
                {
                    fallback = material;
                }
            }
        }

        if (fallback == null)
        {
            // The replacement block has no geometry at all (air, a barrier, ...). Fall back to its particle
            // sprite so that the source geometry at least keeps a valid texture.
            fallback = model.particleMaterial();
            if (fallback == null)
            {
                return null;
            }
            animated = fallback.sprite().contents().isAnimated();
        }

        return new ReplacementModelData(perFace, fallback, state, translucent, animated);
    }

    /**
     * @param perFace   sprite per cull-face bucket, indexed by {@link Direction#get3DDataValue()} with the
     *                  last slot holding the "no cull face" bucket; entries may be {@code null}
     * @param fallback  sprite to use when the requested bucket is empty
     */
    private record ReplacementModelData(
      Material.Baked[] perFace,
      Material.Baked fallback,
      BlockState state,
      boolean translucent,
      boolean animated)
    {
        private Material.@Nullable Baked materialFor(final @Nullable Direction face)
        {
            return this.perFace[face == null ? NULL_FACE_SLOT : face.get3DDataValue()];
        }
    }
}
