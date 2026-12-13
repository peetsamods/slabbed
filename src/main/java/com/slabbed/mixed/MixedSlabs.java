package com.slabbed.mixed;

import com.slabbed.Slabbed;
import com.slabbed.anchor.SlabPlacementHeightAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.compat.CompatHooks;
import com.slabbed.util.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Explicit same-cell combination of two ordinary slab halves. */
public final class MixedSlabs {
    public static final String PATH = "mixed_slab";
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Slabbed.MOD_ID, PATH);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, Slabbed.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Slabbed.MOD_ID);
    public static final DeferredHolder<Block, MixedSlabBlock> BLOCK = BLOCKS.register(ID.getPath(),
            () -> new MixedSlabBlock(BlockBehaviour.Properties.of().strength(2.0f, 6.0f)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MixedSlabEntity>> ENTITY = ENTITIES.register(ID.getPath(),
            () -> BlockEntityType.Builder.of(MixedSlabEntity::new, BLOCK.get()).build(null));

    private MixedSlabs() { }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ENTITIES.register(bus);
    }

    public static InteractionResult tryCombine(BlockItem item, UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        if (!(item.getBlock() instanceof SlabBlock) || player == null || player.isSpectator()
                || !player.isShiftKeyDown() || !SlabbedConfig.effective(level).mixedSlabs()
                || ModList.get().isLoaded("offgrid")) {
            return InteractionResult.PASS;
        }
        BlockPos pos = context.getClickedPos();
        BlockState existing = level.getBlockState(pos);
        if (!(existing.getBlock() instanceof SlabBlock) || existing.hasBlockEntity()
                || existing.is(item.getBlock()) || CompatHooks.shouldSkipOffset(existing)
                || CompatHooks.shouldSkipOffset(item.getBlock().defaultBlockState()) || !existing.hasProperty(BlockStateProperties.WATERLOGGED)) {
            return InteractionResult.PASS;
        }
        SlabType original = existing.getValue(SlabBlock.TYPE);
        Direction face = context.getClickedFace();
        if (!(original == SlabType.BOTTOM && face == Direction.UP
                || original == SlabType.TOP && face == Direction.DOWN)) {
            return InteractionResult.PASS;
        }
        SlabType other = original == SlabType.BOTTOM ? SlabType.TOP : SlabType.BOTTOM;
        BlockState held = item.getBlock().defaultBlockState();
        if (held.hasBlockEntity() || !held.hasProperty(BlockStateProperties.WATERLOGGED)
                || !standardHalf(existing, original) || !standardHalf(held.setValue(SlabBlock.TYPE, other), other)) {
            return InteractionResult.PASS;
        }
        double height = SlabSupport.getYOffset(level, pos, existing);
        var halfSteps = SlabPlacementHeightAttachment.exactHalfSteps(height);
        if (halfSteps.isEmpty() || Math.abs(context.getClickLocation().y - (pos.getY() + height + 0.5d)) > 1.0e-4d) {
            return InteractionResult.PASS;
        }
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, face, context.getItemInHand())) {
            return InteractionResult.FAIL;
        }
        double y = pos.getY() + height + (other == SlabType.TOP ? 0.5d : 0.0d);
        if (!level.noCollision(null, new AABB(pos.getX(), y, pos.getZ(), pos.getX() + 1, y + 0.5d, pos.getZ() + 1))) {
            return InteractionResult.FAIL;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        BlockState combined = BLOCK.get().defaultBlockState();
        if (!level.setBlock(pos, combined, Block.UPDATE_ALL)) {
            return InteractionResult.FAIL;
        }
        if (!(level.getBlockEntity(pos) instanceof MixedSlabEntity entity)) {
            level.setBlock(pos, existing, Block.UPDATE_ALL);
            return InteractionResult.FAIL;
        }

        entity.setMaterials(original == SlabType.BOTTOM ? existing : held,
                original == SlabType.TOP ? existing : held, halfSteps.getAsInt(), player);
        if (!level.captureBlockSnapshots) {
            entity.finishPlacement();
        }
        if (!player.getAbilities().instabuild) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.CONSUME;
    }

    private static boolean standardHalf(BlockState state, SlabType type) {
        if (state.getBlock().hasDynamicShape()) {
            return false;
        }
        var actual = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
        boolean top = type == SlabType.TOP;
        var expected = Shapes.box(0.0d, top ? 0.5d : 0.0d, 0.0d, 1.0d, top ? 1.0d : 0.5d, 1.0d);
        return !Shapes.joinIsNotEmpty(actual, expected, BooleanOp.NOT_SAME);
    }
}
