/*
 * This class is distributed as part of the Botania Mod.
 * Get the Source Code in github:
 * https://github.com/Vazkii/Botania
 *
 * Botania is Open Source and distributed under the
 * Botania License: http://botaniamod.net/license.php
 */
package org.violetmoon.botania.common.block.entity.flower.misc;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.violetmoon.botania.api.block.entity.RadiusDescriptor;
import org.violetmoon.botania.api.block.entity.SpecialFlowerBlockEntity;
import org.violetmoon.botania.api.compat.Sable.SableCompat;
import org.violetmoon.botania.common.block.entity.BotaniaBlockEntities;

public class SolegnoliaBlockEntity extends SpecialFlowerBlockEntity {
	private static final double RANGE = 5;
	private static final double RANGE_MINI = 1;

	private static final Set<SolegnoliaBlockEntity> clientFlowers = Collections.newSetFromMap(new WeakHashMap<>());
	private static final Set<SolegnoliaBlockEntity> serverFlowers = Collections.newSetFromMap(new WeakHashMap<>());

	private boolean added = false;

	protected SolegnoliaBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	public SolegnoliaBlockEntity(BlockPos pos, BlockState state) {
		this(BotaniaBlockEntities.SOLEGNOLIA, pos, state);
	}

	@Override
	public void tickFlower() {
		super.tickFlower();

		if (!added) {
			if (getLevel().isClientSide()) {
				clientFlowers.add(this);
			} else {
				serverFlowers.add(this);
			}
			added = true;
		}
	}

	@Override
	public void setRemoved() {
		super.setRemoved();
		if (getLevel().isClientSide()) {
			clientFlowers.remove(this);
		} else {
			serverFlowers.remove(this);
		}
	}

	public static boolean hasSolegnoliaAround(Entity e) {
		for (var flower : e.level().isClientSide() ? clientFlowers : serverFlowers) {
			// distToCenterSqr would compare the flower's plot-grid position (when it sits on a sub-level) against
			// the world-space entity, giving an astronomical distance that never matches. Measure with the
			// sub-level poses instead so a flower on a sub-level guards world-space items (and vice versa); this
			// reduces to the plain centre distance in the regular world.
			if (!flower.isPowered() && flower.getLevel() == e.level()
					&& SableCompat.distanceSqr(flower.getLevel(),
							Vec3.atCenterOf(flower.getEffectivePos()), e.position())
							<= flower.getRange() * flower.getRange()) {
				return true;
			}
		}
		return false;
	}

	public double getRange() {
		return RANGE;
	}

	@Override
	public RadiusDescriptor getRadius() {
		return new RadiusDescriptor.Circle(getEffectivePos(), getRange());
	}

	public static class Mini extends SolegnoliaBlockEntity {
		public Mini(BlockPos pos, BlockState state) {
			super(BotaniaBlockEntities.SOLEGNOLIA_PETITE, pos, state);
		}

		@Override
		public double getRange() {
			return RANGE_MINI;
		}
	}

}
