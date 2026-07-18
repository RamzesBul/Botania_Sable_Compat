/*
 * This class is distributed as part of the Botania Mod.
 * Get the Source Code in github:
 * https://github.com/Vazkii/Botania
 *
 * Botania is Open Source and distributed under the
 * Botania License: http://botaniamod.net/license.php
 */
package org.violetmoon.botania.common.block.entity.flower.functional;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

import org.violetmoon.botania.api.block.entity.FunctionalFlowerBlockEntity;
import org.violetmoon.botania.api.block.entity.RadiusDescriptor;
import org.violetmoon.botania.api.compat.Sable.SableCompat;
import org.violetmoon.botania.common.block.entity.BotaniaBlockEntities;
import org.violetmoon.botania.common.lib.BotaniaTags;
import org.violetmoon.botania.xplat.BotaniaConfig;

public class JadedAmaranthusBlockEntity extends FunctionalFlowerBlockEntity {
	private static final int COST = 100;
	final int RANGE = 4;

	public JadedAmaranthusBlockEntity(BlockPos pos, BlockState state) {
		super(BotaniaBlockEntities.JADED_AMARANTHUS, pos, state);
	}

	@Override
	public void tickFlower() {
		super.tickFlower();

		if (getLevel().isClientSide() || isPowered() || getMana() < COST || !shouldUpdateThisTick()) {
			return;
		}
		Optional<HolderSet.Named<Block>> flowersTag =
				BuiltInRegistries.BLOCK.getTag(BotaniaTags.Blocks.SMALL_MYSTICAL_FLOWERS);
		if (flowersTag.flatMap(holders -> holders.stream().findAny()).isEmpty()) {
			// missing or empty flowers tag
			return;
		}

		BlockPos pos = new BlockPos(
				getEffectivePos().getX() - RANGE + getLevel().getRandom().nextInt(RANGE * 2 + 1),
				getEffectivePos().getY() + RANGE,
				getEffectivePos().getZ() - RANGE + getLevel().getRandom().nextInt(RANGE * 2 + 1)
		);

		BlockPos up = pos.above();

		for (int i = 0; i < RANGE * 2; i++) {
			var randomFlower = flowersTag.get().getRandomElement(getLevel().getRandom());
			if (randomFlower.isEmpty()) {
				// shouldn't be possible, but just in case
				continue;
			}
			BlockState flower = randomFlower.get().value().defaultBlockState();
			// Resolve each column cell to whichever level physically occupies it: cells over the flower's own
			// sub-level round-trip back to it (grow on the platform), cells past its edge or below resolve to the
			// world or a neighbouring sub-level (grow there). Without this, a flower on a sub-level only ever
			// probes plot-grid space and never reaches the surrounding world. A no-op in the plain world.
			BlockPos target = SableCompat.resolveCellAcrossLevels(getLevel(), getEffectivePos(), up);
			if (getLevel().isEmptyBlock(target) && flower.canSurvive(getLevel(), target)) {
				if (BotaniaConfig.common().blockBreakParticles()) {
					getLevel().levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, target, Block.getId(flower));
				}
				getLevel().setBlockAndUpdate(target, flower);
				getLevel().gameEvent(null, GameEvent.BLOCK_PLACE, target);
				addMana(-COST);

				break;
			}

			up = pos;
			pos = pos.below();
		}
	}

	@Override
	protected int getUpdateInterval() {
		return 30;
	}

	@Override
	public int getColor() {
		return 0x961283;
	}

	@Override
	public RadiusDescriptor getRadius() {
		return RadiusDescriptor.Rectangle.square(getEffectivePos(), RANGE);
	}

	@Override
	public int getMaxMana() {
		return COST;
	}

}
