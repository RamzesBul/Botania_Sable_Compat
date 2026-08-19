/*
 * This class is distributed as part of the Botania Mod.
 * Get the Source Code in github:
 * https://github.com/Vazkii/Botania
 *
 * Botania is Open Source and distributed under the
 * Botania License: http://botaniamod.net/license.php
 */
package org.violetmoon.botania.common.item;

import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import org.violetmoon.botania.api.block.entity.BindableSpecialFlowerBlockEntity;
import org.violetmoon.botania.api.block.entity.FunctionalFlowerBlockEntity;
import org.violetmoon.botania.api.block.entity.GeneratingFlowerBlockEntity;
import org.violetmoon.botania.api.compat.Sable.SableCompat;
import org.violetmoon.botania.api.mana.ManaCollector;
import org.violetmoon.botania.api.mana.ManaPool;
import org.violetmoon.botania.api.mana.ManaReceiver;
import org.violetmoon.botania.common.helper.BlockEntityHelper;

public class FloralObedienceStickItem extends Item {

	public FloralObedienceStickItem(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult useOn(UseOnContext ctx) {
		Level world = ctx.getLevel();
		BlockPos pos = ctx.getClickedPos();
		return applyStick(world, pos)
				? InteractionResult.sidedSuccess(world.isClientSide())
				: InteractionResult.PASS;
	}

	public static boolean applyStick(Level world, BlockPos pos) {
		var receiver = ManaReceiver.LOOKUP.find(world, pos, null);
		if (receiver instanceof ManaPool || receiver instanceof ManaCollector) {
			int range = receiver instanceof ManaPool
					? FunctionalFlowerBlockEntity.LINK_RANGE
					: GeneratingFlowerBlockEntity.LINK_RANGE;

			double rangeSqr = (double) range * range;
			// A flower reached through one of the cross-level scans below can also show up in the local scan when it
			// shares the clicked block's sub-level, and binding it twice would draw the particle beam twice.
			Set<BlockPos> bound = new HashSet<>();

			BiConsumer<BlockPos, BlockEntity> bind = (candidatePos, blockEntity) -> {
				if (blockEntity instanceof BindableSpecialFlowerBlockEntity<?> bindable
						&& bindable.wouldBeValidBinding(pos) && bound.add(candidatePos.immutable())) {
					bindable.setBindingPos(pos);
					WandOfTheForestItem.doParticleBeamWithOffset(world, candidatePos, pos);
				}
			};

			BlockEntityHelper.scanChunkBlockEntities(world,
					BlockEntityHelper.chunksAroundBlock(pos, range),
					BlockEntityHelper.radiusSphere(pos, range),
					blockEntity -> blockEntity
			).forEach(blockEntity -> bind.accept(blockEntity.getBlockPos(), blockEntity));

			BiConsumer<BlockPos, BlockEntity> bindAcrossLevels = (candidatePos, blockEntity) -> {
				// The two positions are in different coordinate spaces here, where a raw distance means nothing.
				if (SableCompat.distanceSqr(world, pos, candidatePos) <= rangeSqr) {
					bind.accept(candidatePos, blockEntity);
				}
			};
			Vec3 worldCenter = SableCompat.transformFromSable(world, Vec3.atCenterOf(pos));
			SableCompat.forEachBlockEntityInNearbySubLevels(world, worldCenter, range, bindAcrossLevels);
			if (SableCompat.isOnSubLevel(world, pos)) {
				SableCompat.forEachWorldBlockEntityNear(world, worldCenter, range, bindAcrossLevels);
			}

			return true;
		}
		if (world.getBlockEntity(pos) instanceof BindableSpecialFlowerBlockEntity<?> bindableFlower) {
			if (bindableFlower.getBindingPos() == null) {
				bindableFlower.attemptAutoBinding();
			} else {
				bindableFlower.setBindingPos(null);
			}
			return true;
		}

		return false;
	}
}
