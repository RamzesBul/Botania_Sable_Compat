/*
 * This class is distributed as part of the Botania Mod.
 * Get the Source Code in github:
 * https://github.com/Vazkii/Botania
 *
 * Botania is Open Source and distributed under the
 * Botania License: http://botaniamod.net/license.php
 */
package org.violetmoon.botania.common.block.entity.corporea;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.violetmoon.botania.api.corporea.CorporeaHelper;
import org.violetmoon.botania.api.corporea.CorporeaRequestMatcher;
import org.violetmoon.botania.api.corporea.CorporeaRequestor;
import org.violetmoon.botania.api.corporea.CorporeaSpark;
import org.violetmoon.botania.common.block.entity.BotaniaBlockEntities;
import org.violetmoon.botania.common.helper.FilterHelper;
import org.violetmoon.botania.xplat.BlockInventoryAccess;
import org.violetmoon.botania.xplat.XplatAbstractions;

import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.UnknownNullability;

public class CorporeaFunnelBlockEntity extends BaseCorporeaBlockEntity implements CorporeaRequestor {
	private static final int[] ROTATION_TO_STACK_SIZE = { 1, 2, 4, 8, 16, 32, 48, 64 };

	// will be both non-null on server side whenever it matters; always null on client side
	private @UnknownNullability BlockInventoryAccess oneBelowAccess;
	private @UnknownNullability BlockInventoryAccess twoBelowAccess;

	public CorporeaFunnelBlockEntity(BlockPos pos, BlockState state) {
		super(BotaniaBlockEntities.CORPOREA_FUNNEL, pos, state);
	}

	@Override
	public void setLevel(Level level) {
		super.setLevel(level);
		if (level instanceof ServerLevel serverLevel) {
			initAdjacentInventories(serverLevel);
		}
	}

	private void initAdjacentInventories(ServerLevel level) {
		XplatAbstractions xplatAbstractions = XplatAbstractions.instance();
		BlockPos below = getBlockPos().below();
		oneBelowAccess = xplatAbstractions.getInventoryAccess(level, below, Direction.UP, true);
		twoBelowAccess = xplatAbstractions.getInventoryAccess(level, below.below(), Direction.UP, true);
	}

	public void doRequest() {
		CorporeaSpark spark = getSpark();
		if (spark != null && spark.getMaster() != null) {
			WeightedRandomList<FilterHelper.WeightedItemStack> filter = FilterHelper.getWeightedFiltersOnBlock(level, getBlockPos(),
					(itemFrame, stack) -> stack.copyWithCount(ROTATION_TO_STACK_SIZE[itemFrame.getRotation()]),
					(itemFrame, stack) -> stack.getCount());
			if (!filter.isEmpty()) {
				ItemStack stack = filter.getRandom(level.getRandom())
						.map(FilterHelper.WeightedItemStack::stack)
						.orElse(ItemStack.EMPTY);

				if (!stack.isEmpty()) {
					var matcher = CorporeaHelper.instance().createMatcher(stack, true);
					doCorporeaRequest(matcher, stack.getCount(), spark, null);
				}
			}
		}
	}

	@Override
	public void doCorporeaRequest(CorporeaRequestMatcher request, int count, CorporeaSpark spark, @Nullable LivingEntity entity) {

		List<ItemStack> stacks = CorporeaHelper.instance().requestItem(request, count, spark, entity, true).stacks();
		spark.onItemsRequested(stacks);
		for (ItemStack reqStack : stacks) {
			if (!insertBelow(reqStack, 1, oneBelowAccess)
					&& !insertBelow(reqStack, 2, twoBelowAccess)) {
				ItemEntity item = new ItemEntity(level, spark.entity().getX(), spark.entity().getY(), spark.entity().getZ(), reqStack);
				level.addFreshEntity(item);
			}
		}
	}
	private boolean insertBelow(ItemStack stack, int offset, BlockInventoryAccess localAccess) {
		if (localAccess.hasInventory()) {
			return localAccess.insertEntirely(stack);
		}

		BlockPos localBelow = worldPosition.below(offset);
		SubLevelAccess funnelSubLevel = SableCompanion.INSTANCE.getContaining(level, worldPosition);
		BlockInventoryAccess access = SableCompanion.INSTANCE.runIncludingSubLevels(
				level, Vec3.atCenterOf(localBelow), true, funnelSubLevel, (subLevel, pos) -> {
					if (pos.equals(localBelow)) {
						return null;
					}
					BlockInventoryAccess candidate = XplatAbstractions.instance().getInventoryAccess(level, pos, Direction.UP, false);
					return candidate != null && candidate.hasInventory() ? candidate : null;
				});
		return access != null && access.insertEntirely(stack);
	}

}
