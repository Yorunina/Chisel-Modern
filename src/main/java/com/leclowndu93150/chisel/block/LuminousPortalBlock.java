package com.leclowndu93150.chisel.block;

import com.leclowndu93150.chisel.api.IChiselItem;
import com.leclowndu93150.chisel.api.block.VariationData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class LuminousPortalBlock extends BlockCarvable {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public final String variant;
    public final boolean transparent;

    public LuminousPortalBlock(Properties properties, VariationData variation) {
        super(settings(properties, variation.name()), variation, "luminous_portal");
        String name = variation.name();
        transparent = isTransparent(name);
        variant = name.startsWith("transparent_") ? name.substring("transparent_".length()) : name;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    public static boolean isSky(String name) {
        return name.equals("veil") || name.equals("cliffs") || name.equals("hercules");
    }

    private static boolean isTransparent(String name) {
        return isSky(name) || name.startsWith("transparent_");
    }

    private static Properties settings(Properties properties, String name) {
        if (isTransparent(name)) {
            properties.noCollission().noOcclusion().noParticlesOnBreak().isSuffocating((s, l, p) -> false)
                    .isViewBlocking((s, l, p) -> false).isValidSpawn((s, l, p, type) -> false);
        }
        return properties.lightLevel(state -> isSky(name) ? 5 : 10);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return transparent ? RenderShape.INVISIBLE : super.getRenderShape(state);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!transparent) return super.getShape(state, level, pos, context);
        if (context instanceof EntityCollisionContext entity && entity.getEntity() instanceof Player player
                && player.isHolding(stack -> stack.getItem() instanceof IChiselItem
                || stack.getItem() instanceof BlockItem item && item.getBlock() instanceof LuminousPortalBlock portal && portal.transparent)) {
            return Shapes.block();
        }
        return Shapes.empty();
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return transparent || super.propagatesSkylightDown(state, level, pos);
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
