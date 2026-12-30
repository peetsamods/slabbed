package com.slabbed.mixed;

import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.util.SlabSupport;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.Set;

/** Owns the same-cell placement of two different slab materials. */
public final class MixedSlabs {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("slabbed", "mixed_slab");
    public static final MixedSlabBlock BLOCK = Registry.register(
            BuiltInRegistries.BLOCK, ID, new MixedSlabBlock(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, ID)).strength(2.0f, 6.0f)));
    public static final BlockEntityType<MixedSlabEntity> ENTITY_TYPE = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE, ID,
            new BlockEntityType<>(MixedSlabEntity::new, Set.of(BLOCK)));

    private MixedSlabs() {
    }

    public static void register() {
        // Initialize the shared registries before loading a world.
    }

    public static InteractionResult tryCombine(BlockItem item, UseOnContext context) {
        Player player = context.getPlayer();
        if (!(item.getBlock() instanceof SlabBlock) || player == null || player.isSpectator()
                || !player.isShiftKeyDown() || !SlabAnchorAttachment.FROZEN_DY_ENABLED
                || !com.slabbed.config.SlabbedConfig.effective(context.getLevel()).mixedSlabs()
                || FabricLoader.getInstance().isModLoaded("offgrid")) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState existing = level.getBlockState(pos);
        if (!SlabSupport.isTaggedSlab(existing) || existing.hasBlockEntity()
                || existing.getBlock() == item.getBlock()) {
            return InteractionResult.PASS;
        }
        boolean currentIsBottom = existing.getValue(SlabBlock.TYPE) == SlabType.BOTTOM;
        boolean currentIsTop = existing.getValue(SlabBlock.TYPE) == SlabType.TOP;
        if (!(currentIsBottom && context.getClickedFace() == Direction.UP
                || currentIsTop && context.getClickedFace() == Direction.DOWN)) {
            return InteractionResult.PASS;
        }
        BlockState held = item.getBlock().defaultBlockState();
        if (!SlabSupport.isTaggedSlab(held) || held.hasBlockEntity()
                || !isStandardHalf(level, pos, existing, currentIsTop)
                || !isStandardHalf(level, pos, held.setValue(SlabBlock.TYPE,
                        currentIsBottom ? SlabType.TOP : SlabType.BOTTOM), currentIsBottom)) {
            return InteractionResult.PASS;
        }
        double dy = SlabSupport.getYOffset(level, pos, existing);
        double joinY = pos.getY() + dy + 0.5d;
        if (!Double.isFinite(dy) || Math.abs(context.getClickLocation().y - joinY) > 1.0e-4d) {
            return InteractionResult.PASS;
        }
        if (!level.mayInteract(player, pos)
                || !player.mayUseItemAt(pos, context.getClickedFace(), context.getItemInHand())) {
            return InteractionResult.FAIL;
        }
        double y = pos.getY() + dy + (currentIsBottom ? 0.5d : 0.0d);
        AABB incomingHalf = new AABB(pos.getX(), y, pos.getZ(), pos.getX() + 1, y + 0.5d, pos.getZ() + 1);
        if (!level.noCollision(null, incomingHalf)) {
            return InteractionResult.FAIL;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        BlockState mixed = BLOCK.defaultBlockState();
        double oldStoredDy = SlabAnchorAttachment.storedPlacementDy(level, pos);
        if (!level.setBlock(pos, mixed, Block.UPDATE_ALL)) {
            return InteractionResult.FAIL;
        }
        if (!(level.getBlockEntity(pos) instanceof MixedSlabEntity entity)) {
            level.setBlock(pos, existing, Block.UPDATE_ALL);
            if (Double.isFinite(oldStoredDy)) {
                SlabAnchorAttachment.writePlacementDy(level, pos, oldStoredDy);
            }
            return InteractionResult.FAIL;
        }
        entity.setMaterials(currentIsBottom ? existing : held, currentIsBottom ? held : existing);
        // The first slab's visible position is the height of the completed pair.
        SlabAnchorAttachment.writePlacementDy(level, pos, dy);
        level.sendBlockUpdated(pos, mixed, mixed, Block.UPDATE_CLIENTS);
        BlockSoundSet sound = held.getSounds(level);
        sound.placeSound().ifPresent(event -> level.playSound(null, pos, event.value(), SoundSource.BLOCKS,
                (sound.volume() + 1.0f) / 2.0f, sound.pitch() * 0.8f));
        level.gameEvent(player, GameEvent.BLOCK_PLACE, pos);
        player.awardStat(Stats.ITEM_USED.get(item));
        if (!player.hasInfiniteMaterials()) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean isStandardHalf(Level level, BlockPos pos, BlockState state, boolean top) {
        var actual = SlabSupport.unloweredCollisionShape(state, level, pos, CollisionContext.empty());
        var expected = Shapes.box(0.0d, top ? 0.5d : 0.0d, 0.0d, 1.0d, top ? 1.0d : 0.5d, 1.0d);
        return !Shapes.joinIsNotEmpty(actual, expected, BooleanOp.NOT_SAME);
    }
}
