package com.slabbed.mixed;

import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.util.SlabSupport;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.enums.SlabType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.state.property.Properties;
import net.minecraft.stat.Stats;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.function.BooleanBiFunction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.EmptyBlockView;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;

/** Owns the explicit placement of different slab materials in one cell. */
public final class MixedSlabs {
    public static final Identifier ID = Identifier.of("slabbed", "mixed_slab");
    public static final MixedSlabBlock BLOCK = Registry.register(Registries.BLOCK, ID,
            new MixedSlabBlock(AbstractBlock.Settings.create()
                    .registryKey(RegistryKey.of(RegistryKeys.BLOCK, ID)).strength(2.0f, 6.0f)));
    public static final BlockEntityType<MixedSlabEntity> ENTITY_TYPE = Registry.register(
            Registries.BLOCK_ENTITY_TYPE, ID, FabricBlockEntityTypeBuilder.create(MixedSlabEntity::new, BLOCK).build());

    private MixedSlabs() { }

    public static void register() {
        // Initialize the block and its entity before worlds load.
    }

    public static ActionResult tryCombine(BlockItem item, ItemUsageContext context) {
        PlayerEntity player = context.getPlayer();
        World world = context.getWorld();
        if (!(item.getBlock() instanceof SlabBlock) || player == null || player.isSpectator() || !player.isSneaking()
                || !SlabAnchorAttachment.FROZEN_DY_ENABLED || !SlabbedConfig.effective(world).mixedSlabs()
                || FabricLoader.getInstance().isModLoaded("offgrid")) {
            return ActionResult.PASS;
        }
        BlockPos pos = context.getBlockPos();
        BlockState existing = world.getBlockState(pos);
        if (!(existing.getBlock() instanceof SlabBlock) || existing.hasBlockEntity()
                || existing.isOf(item.getBlock()) || !existing.contains(Properties.WATERLOGGED)) {
            return ActionResult.PASS;
        }
        SlabType original = existing.get(SlabBlock.TYPE);
        Direction face = context.getSide();
        if (!(original == SlabType.BOTTOM && face == Direction.UP
                || original == SlabType.TOP && face == Direction.DOWN)) {
            return ActionResult.PASS;
        }

        SlabType other = original == SlabType.BOTTOM ? SlabType.TOP : SlabType.BOTTOM;
        BlockState held = item.getBlock().getDefaultState();
        if (held.hasBlockEntity() || !held.contains(Properties.WATERLOGGED)
                || !standardHalf(existing, original) || !standardHalf(held.with(SlabBlock.TYPE, other), other)) {
            return ActionResult.PASS;
        }
        double dy = SlabSupport.getYOffset(world, pos, existing);
        if (!Double.isFinite(dy) || Math.abs(context.getHitPos().y - (pos.getY() + dy + 0.5d)) > 1.0e-4d) {
            return ActionResult.PASS;
        }
        if (!world.canPlayerModifyAt(player, pos) || !player.canPlaceOn(pos, face, context.getStack())) {
            return ActionResult.FAIL;
        }
        double y = pos.getY() + dy + (other == SlabType.TOP ? 0.5d : 0.0d);
        if (!world.isSpaceEmpty(null, new Box(pos.getX(), y, pos.getZ(), pos.getX() + 1, y + 0.5, pos.getZ() + 1))) {
            return ActionResult.FAIL;
        }
        if (world.isClient()) return ActionResult.SUCCESS;

        BlockState combined = BLOCK.getDefaultState();
        var prior = SlabAnchorAttachment.rawPlacementDyFact(world, pos);
        boolean modern = SlabAnchorAttachment.isModernPlacement(world, pos);
        if (!world.setBlockState(pos, combined, Block.NOTIFY_ALL)) return ActionResult.FAIL;
        if (!(world.getBlockEntity(pos) instanceof MixedSlabEntity entity)) {
            world.setBlockState(pos, existing, Block.NOTIFY_ALL);
            if (prior.present()) SlabAnchorAttachment.writePlacementDyBatch(world, Map.of(pos, prior.rawBits()));
            if (modern) SlabAnchorAttachment.markPostPolicyPlacements(world, List.of(pos));
            return ActionResult.FAIL;
        }

        entity.setMaterials(original == SlabType.BOTTOM ? existing : held, original == SlabType.TOP ? existing : held);
        SlabAnchorAttachment.writePlacementDyBatch(world, Map.of(pos, Double.doubleToRawLongBits(dy)));
        SlabAnchorAttachment.markPostPolicyPlacements(world, List.of(pos));
        world.updateListeners(pos, combined, combined, Block.NOTIFY_LISTENERS);
        BlockSoundGroup sound = held.getSoundGroup();
        world.playSound(null, pos, sound.getPlaceSound(), SoundCategory.BLOCKS,
                (sound.getVolume() + 1.0f) / 2.0f, sound.getPitch() * 0.8f);
        world.emitGameEvent(player, GameEvent.BLOCK_PLACE, pos);
        player.incrementStat(Stats.USED.getOrCreateStat(item));
        if (!player.isInCreativeMode()) context.getStack().decrement(1);
        return ActionResult.CONSUME;
    }

    private static boolean standardHalf(BlockState state, SlabType type) {
        if (state.getBlock().hasDynamicBounds()) return false;
        var actual = state.getCollisionShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN, ShapeContext.absent());
        boolean top = type == SlabType.TOP;
        var expected = VoxelShapes.cuboid(0.0d, top ? 0.5d : 0.0d, 0.0d, 1.0d, top ? 1.0d : 0.5d, 1.0d);
        return !VoxelShapes.matchesAnywhere(actual, expected, BooleanBiFunction.NOT_SAME);
    }
}
