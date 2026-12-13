package com.slabbed.placement;

import com.slabbed.util.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Recomputes horizontal connections after the cell's saved placement height changes. */
public final class ConnectorPlacementSettle {
    private ConnectorPlacementSettle() { }

    public static void afterHeightPublished(
            ServerLevel world,
            BlockPos placedPos
    ) {
        LevelChunk placedChunk = world.getChunkSource().getChunkNow(
                placedPos.getX() >> 4, placedPos.getZ() >> 4);
        if (placedChunk == null) {
            return;
        }
        BlockState originalPlaced = placedChunk.getBlockState(placedPos);
        if (!SlabSupport.hasHorizontalConnectionGeometry(originalPlaced)) {
            return;
        }

        BlockState settledPlaced = originalPlaced;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos neighborPos = placedPos.relative(direction);
            LevelChunk neighborChunk = world.getChunkSource().getChunkNow(
                    neighborPos.getX() >> 4, neighborPos.getZ() >> 4);
            if (neighborChunk == null) {
                continue;
            }
            BlockState candidate = settledPlaced.updateShape(
                    direction,
                    neighborChunk.getBlockState(neighborPos),
                    world,
                    placedPos,
                    neighborPos);
            if (candidate.getBlock() == originalPlaced.getBlock()) {
                settledPlaced = candidate;
            }
        }
        if (settledPlaced != originalPlaced) {
            world.setBlock(
                    placedPos,
                    settledPlaced,
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        BlockState publishedPlaced = placedChunk.getBlockState(placedPos);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos neighborPos = placedPos.relative(direction);
            LevelChunk neighborChunk = world.getChunkSource().getChunkNow(
                    neighborPos.getX() >> 4, neighborPos.getZ() >> 4);
            if (neighborChunk == null) {
                continue;
            }
            BlockState originalNeighbor = neighborChunk.getBlockState(neighborPos);
            if (!SlabSupport.hasHorizontalConnectionGeometry(originalNeighbor)) {
                continue;
            }
            BlockState settledNeighbor = originalNeighbor.updateShape(
                    direction.getOpposite(),
                    publishedPlaced,
                    world,
                    neighborPos,
                    placedPos);
            if (settledNeighbor != originalNeighbor
                    && settledNeighbor.getBlock() == originalNeighbor.getBlock()) {
                world.setBlock(
                        neighborPos,
                        settledNeighbor,
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }
}
