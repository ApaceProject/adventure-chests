package adventurechests.mixin;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.context.LootContextParameterSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import adventurechests.ChestBlocks;

import java.util.ArrayList;
import java.util.List;

@Mixin(AbstractBlock.class)
abstract class AbstractBlockMixin
{
	@Inject(method = "getDroppedStacks(Lnet/minecraft/block/BlockState;Lnet/minecraft/loot/context/LootContextParameterSet$Builder;)Ljava/util/List;", at = @At("HEAD"), cancellable = true)
	private void adventureChests$dropNothingForChests(BlockState state, LootContextParameterSet.Builder builder, CallbackInfoReturnable<List<ItemStack>> callbackInfo)
	{
		try
		{
			if (ChestBlocks.isChest(state) && ChestBlocks.getInstanceId(builder.getWorld()) != null)
			{
				callbackInfo.setReturnValue(new ArrayList<>());
			}
		}
		catch (Throwable ignored)
		{
		}
	}
}
