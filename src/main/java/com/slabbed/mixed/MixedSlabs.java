package com.slabbed.mixed;

import com.slabbed.Slabbed;
import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.loader.Loader;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.Set;
import com.slabbed.util.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;


/** Owns the same-cell placement of two different slab materials. */
public final class MixedSlabs {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Slabbed.MOD_ID, "mixed_slab");
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, Slabbed.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Slabbed.MOD_ID);
    public static final DeferredHolder<Block, MixedSlabBlock> BLOCK = BLOCKS.register(ID.getPath(), id ->
            new MixedSlabBlock(BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, id))
                    .strength(2.0f, 6.0f)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MixedSlabEntity>> ENTITY_TYPE =
            ENTITIES.register(ID.getPath(), () -> new BlockEntityType<>(MixedSlabEntity::new, Set.of(BLOCK.get())));

    private MixedSlabs() { }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ENTITIES.register(bus);
    }

    public static InteractionResult tryCombine(BlockItem item, UseOnContext context) {
        Player player = context.getPlayer();
        if (!(item.getBlock() instanceof SlabBlock) || player == null || player.isSpectator()
                || !player.isShiftKeyDown() || !SlabAnchorAttachment.FROZEN_DY_ENABLED
                || !SlabbedConfig.effective(context.getLevel()).mixedSlabs()
                || Loader.isModLoaded("offgrid")) {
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

        BlockState mixed = BLOCK.get().defaultBlockState();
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
        entity.setMaterials(currentIsBottom ? existing : held, currentIsBottom ? held : existing, dy, player);
        if (!level.captureBlockSnapshots) {
            entity.finishPlacement();
        }
        if (!player.hasInfiniteMaterials()) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean isStandardHalf(Level level, BlockPos pos, BlockState state, boolean top) {
        var actual = SlabSupport.unloweredCollisionShape(state, level, pos);
        var expected = Shapes.box(0.0d, top ? 0.5d : 0.0d, 0.0d, 1.0d, top ? 1.0d : 0.5d, 1.0d);
        return !Shapes.joinIsNotEmpty(actual, expected, BooleanOp.NOT_SAME);
    }
}
