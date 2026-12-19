package com.leclowndu93150.chisel.block;

import com.leclowndu93150.chisel.api.block.VariationData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * Glass block variant that properly culls adjacent faces of the same block type.
 * This makes glass blocks transparent like vanilla glass when placed next to each other.
 */
public class BlockCarvableGlass extends BlockCarvable {
    private final boolean clearGlass;

    public BlockCarvableGlass(Properties properties, VariationData variation, String blockType) {
        super(properties, variation, blockType);
        clearGlass = (blockType.equals("glass") && variation.name().equals("terrain_glassnoborder"))
                || (blockType.equals("glass_stained/white") && variation.name().equals("clear"));
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return clearGlass || super.propagatesSkylightDown(state, level, pos);
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return clearGlass ? 1.0F : super.getShadeBrightness(state, level, pos);
    }

    @Override
    public boolean shouldDisplayFluidOverlay(BlockState state, BlockAndTintGetter level, BlockPos pos, FluidState fluid) {
        return clearGlass || super.shouldDisplayFluidOverlay(state, level, pos, fluid);
    }

    @Override
    public boolean skipRendering(BlockState state, BlockState adjacentBlockState, Direction side) {
        return adjacentBlockState.is(this) || super.skipRendering(state, adjacentBlockState, side);
    }
}
