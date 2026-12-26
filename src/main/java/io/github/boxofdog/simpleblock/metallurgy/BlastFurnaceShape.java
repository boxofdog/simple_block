package io.github.boxofdog.simpleblock.metallurgy;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The outline and collision of the furnace's blocks, cut from the whole furnace: its eight-sided footing,
 * hearth and narrowing stack (each approximated by three boxes) and the four columns under the mantle.
 * It is the same from every side, so it does not depend on the facing. The hopper is a whole block.
 */
final class BlastFurnaceShape {
	/** Across the flats from the center (pixels), bottom and top (pixels above the ground) of each round part. */
	private static final double[][] ROUND = {
		{24, 0, 3}, {16, 3, 26}, {21, 26, 34}, {23.6, 34, 37}, {22, 37, 45}, {20, 45, 53}, {18.9, 53, 61}, {17, 61, 69}, {15.5, 69, 80}};
	private static final double CENTER = 24.0;
	private static final VoxelShape[] SHAPES = new VoxelShape[3 * 3 * BlastFurnaceStructure.LAYERS];

	static {
		for (int layer = 0; layer < BlastFurnaceStructure.LAYERS; layer++) {
			for (int dx = 0; dx < 3; dx++) {
				for (int dz = 0; dz < 3; dz++) {
					SHAPES[index(dx, layer, dz)] = layer == BlastFurnaceStructure.HOPPER_LAYER ? Shapes.block() : cut(dx, layer, dz);
				}
			}
		}
	}

	private BlastFurnaceShape() {
	}

	static VoxelShape of(int dx, int layer, int dz) {
		return SHAPES[index(dx, layer, dz)];
	}

	private static int index(int dx, int layer, int dz) {
		return (layer * 3 + dx) * 3 + dz;
	}

	private static VoxelShape cut(int dx, int layer, int dz) {
		VoxelShape shape = Shapes.empty();
		for (double[] part : ROUND) {
			double r = part[0];
			double side = r * Math.tan(Math.PI / 8.0);
			double square = r * Math.sqrt(0.5);
			for (double[] half : new double[][] {{r, side}, {side, r}, {square, square}}) {
				shape = Shapes.or(shape, box(dx, layer, dz, CENTER - half[0], part[1], CENTER - half[1], CENTER + half[0], part[2], CENTER + half[1]));
			}
		}
		for (double x : new double[] {7.0, 37.0}) {
			for (double z : new double[] {7.0, 37.0}) {
				shape = Shapes.or(shape, box(dx, layer, dz, x, 3.0, z, x + 4.0, 34.0, z + 4.0));
			}
		}
		return shape.optimize();
	}

	/** The part of a box of the whole furnace (pixels from its north-west bottom corner) that is in one of its blocks. */
	private static VoxelShape box(int dx, int layer, int dz, double x1, double y1, double z1, double x2, double y2, double z2) {
		double ox = dx * 16.0;
		double oy = layer * 16.0;
		double oz = dz * 16.0;
		x1 = Math.max(x1 - ox, 0.0);
		y1 = Math.max(y1 - oy, 0.0);
		z1 = Math.max(z1 - oz, 0.0);
		x2 = Math.min(x2 - ox, 16.0);
		y2 = Math.min(y2 - oy, 16.0);
		z2 = Math.min(z2 - oz, 16.0);
		return x1 < x2 && y1 < y2 && z1 < z2 ? Block.box(x1, y1, z1, x2, y2, z2) : Shapes.empty();
	}
}
