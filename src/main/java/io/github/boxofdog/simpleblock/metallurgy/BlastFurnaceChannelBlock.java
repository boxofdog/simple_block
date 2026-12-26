package io.github.boxofdog.simpleblock.metallurgy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * M08: the tapping channel, the block in front of the furnace's middle: an iron spout on two legs,
 * sloping from the tap to the mold beyond (its trough stands a little above its own block). It shows molten metal
 * running while the furnace {@link #POURING pours} a cast.
 */
public class BlastFurnaceChannelBlock extends BlastFurnaceAttachmentBlock {
	public static final BooleanProperty POURING = BlastFurnaceBlock.POURING;
	private static final VoxelShape NORTH_SOUTH = Block.box(1.0, 0.0, 0.0, 15.0, 16.0, 16.0);
	private static final VoxelShape EAST_WEST = Block.box(0.0, 0.0, 1.0, 16.0, 16.0, 15.0);

	private static final VoxelShape NORTH_SOUTH_SOLID = Block.box(1.0, 0.0, 0.0, 15.0, 23.0, 16.0);
	private static final VoxelShape EAST_WEST_SOLID = Block.box(0.0, 0.0, 1.0, 16.0, 23.0, 15.0);

	public BlastFurnaceChannelBlock(BlockBehaviour.Properties properties) {
		super(properties, 1);
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POURING, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, POURING);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH : EAST_WEST;
	}

	/** The trough's walls stand above the block: solid up to them, as a fence is. */
	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH_SOLID : EAST_WEST_SOLID;
	}
}
