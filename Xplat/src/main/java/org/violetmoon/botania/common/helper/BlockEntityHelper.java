/*
 * This class is distributed as part of the Botania Mod.
 * Get the Source Code in github:
 * https://github.com/Vazkii/Botania
 *
 * Botania is Open Source and distributed under the
 * Botania License: http://botaniamod.net/license.php
 */

package org.violetmoon.botania.common.helper;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import org.violetmoon.botania.api.compat.Sable.SableCompat;

import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Nullable;

public final class BlockEntityHelper {

	/**
	 * Scans relevant chunks for the nearest block entity within range from the specified center block that matches the
	 * specified predicate.
	 * 
	 * @param level                The level.
	 * @param center               The center block position.
	 * @param rangeLimit           Maximum Euclidean distance from the center block to consider.
	 * @param blockEntityPredicate The predicate the block entity needs to match.
	 * @return Position of the block entity, or <code>null</code> if none was found.
	 */
	@Nullable
	public static BlockPos getClosestMatchingBlockEntity(Level level, BlockPos center,
			int rangeLimit, Predicate<BlockEntity> blockEntityPredicate) {
		double limitSquared = (double) rangeLimit * rangeLimit;
		// Mutable trackers shared by the local and cross-sub-level scans (accessed from the lambda below).
		double[] minDist = { Double.MAX_VALUE };
		BlockPos[] closestPos = { null };

		BiConsumer<BlockPos, BlockEntity> evaluate = (pos, be) -> {
			// Sable-aware distance: candidate and center may sit on different levels/sub-levels.
			double dist = SableCompat.distanceSqr(level, center, pos);
			if (dist <= minDist[0] && dist <= limitSquared && blockEntityPredicate.test(be)) {
				minDist[0] = dist;
				closestPos[0] = pos.immutable();
			}
		};

		// 1) Local scan in the center's own coordinate space (same world, or the same sub-level plot).
		// POIs might be an even more efficient option for this, but there can only be one POI type per block state
		List<ChunkPos> chunkPosList = chunksAroundBlock(center, rangeLimit).toList();

		for (ChunkPos chunkPos : chunkPosList) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(chunkPos.x, chunkPos.z);
			if (chunk != null) {
				chunk.getBlockEntities().forEach(evaluate);
			}
		}

		// 2) Cross-level scan: block-entities of nearby sub-levels, plus (when the center itself is on a
		// sub-level) the surrounding world. Handles every mixed global/sub-level combination in world
		// space; all three helper calls are no-ops when Sable is absent. Double-visiting a candidate is
		// harmless since evaluation is idempotent.
		Vec3 worldCenter = SableCompat.transformFromSable(level, Vec3.atCenterOf(center));
		SableCompat.forEachBlockEntityInNearbySubLevels(level, worldCenter, rangeLimit, evaluate);
		if (SableCompat.isOnSubLevel(level, center)) {
			SableCompat.forEachWorldBlockEntityNear(level, worldCenter, rangeLimit, evaluate);
		}

		return closestPos[0];
	}

	/**
	 * Generates a stream of chunk positions that include all chunks necessary to fully the given square range around
	 * the specified center position.
	 */
	@CheckReturnValue
	public static Stream<ChunkPos> chunksAroundBlock(BlockPos center, int range) {
		ChunkPos start = new ChunkPos(
				SectionPos.blockToSectionCoord(center.getX() - range),
				SectionPos.blockToSectionCoord(center.getZ() - range)
		);
		ChunkPos end = new ChunkPos(
				SectionPos.blockToSectionCoord(center.getX() + range),
				SectionPos.blockToSectionCoord(center.getZ() + range)
		);
		return ChunkPos.rangeClosed(start, end);
	}

	/**
	 * Creates a predicate describing an axis-aligned cube of accepted block positions around a center.
	 * Its side length is (2 * range + 1).
	 */
	@CheckReturnValue
	public static Predicate<BlockPos> rangeCube(BlockPos center, int range) {
		return rangeCuboid(center, range, range);
	}

	/**
	 * Creates a predicate describing an axis-aligned cuboid of accepted block positions around a center.
	 * Its horizontal size is (2 * rangeH + 1) and its height is (2 * rangeV + 1).
	 */
	@CheckReturnValue
	public static Predicate<BlockPos> rangeCuboid(BlockPos center, int rangeH, int rangeV) {
		return pos -> Math.abs(center.getX() - pos.getX()) <= rangeH
				&& Math.abs(center.getY() - pos.getY()) <= rangeV
				&& Math.abs(center.getZ() - pos.getZ()) <= rangeH;
	}

	/**
	 * Creates a predicate describing a sphere with a given radius of accepted block positions around a center.
	 * (Radius is defined based on the block's center position, for both the center block and the position to test.)
	 */
	@CheckReturnValue
	public static Predicate<BlockPos> radiusSphere(BlockPos center, int radius) {
		return pos -> MathHelper.distSqr(center, pos) <= (long) radius * radius;
	}

	/**
	 * Generates a stream of results based on the block entities in a given list of relevant chunks.
	 * (Results can be the block entities themselves, but don't have to be.)
	 *
	 * @param level               The level.
	 * @param relevantChunks      A stream of relevant chunks, e.g. from {@link #chunksAroundBlock(BlockPos, int)}.
	 *                            (Unloaded and partially generated chunks will be ignored.)
	 * @param positionPredicate   A predicate to test the validity of a given block position.
	 * @param blockEntitySelector A selector function that tests a given block entity and returns a non-null value to be
	 *                            included in the output stream. The selector should return <code>null</code> for block
	 *                            entities to be skipped.
	 * @return a stream of the non-null output values generated by the selector function for positions of block entities
	 *         accepted by the position predicate.
	 * @param <T> The type of output values to be included in the stream. (not necessarily extending
	 *            {@link BlockEntity})
	 */
	@CheckReturnValue
	public static <T> Stream<T> scanChunkBlockEntities(Level level, Stream<ChunkPos> relevantChunks,
			Predicate<? super BlockPos> positionPredicate, Function<? super BlockEntity, @Nullable T> blockEntitySelector) {

		return relevantChunks
				.flatMap(chunkPos -> {
					LevelChunk chunk = level.getChunkSource().getChunkNow(chunkPos.x, chunkPos.z);
					return chunk != null
							? chunk.getBlockEntities().values().stream()
									.filter(blockEntity -> positionPredicate.test(blockEntity.getBlockPos()))
									.map(blockEntitySelector)
									.filter(Objects::nonNull)
							: Stream.empty();
				});
	}
}
