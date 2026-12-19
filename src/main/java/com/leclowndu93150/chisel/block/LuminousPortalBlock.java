package com.leclowndu93150.chisel.block;

import com.leclowndu93150.chisel.api.block.VariationData;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

public class LuminousPortalBlock extends BlockCarvable {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public final String variant;

    public LuminousPortalBlock(Properties properties, VariationData variation) {
        super(properties.lightLevel(state -> switch (variation.name()) {
            case "veil", "cliffs", "hercules" -> 5;
            default -> 10;
        }), variation, "luminous_portal");
        this.variant = variation.name();
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction look = context.getNearestLookingDirection();
        return defaultBlockState().setValue(FACING, context.isSecondaryUseActive() ? look : look.getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }
}
