package adventurechests.mixin;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import adventurechests.AdventureEvents;

/**
 * Records block placements for the creator's latched blockPlaced condition.
 * Fabric has no placement event; one block interaction is bracketed instead:
 * the state of the clicked cell and of the cell behind the clicked face is
 * read before the interaction, and compared after it. A cell whose BLOCK
 * became a different one was placed into — a lever that only changed state
 * was not. The manager is per player, so the snapshot fields are safe.
 */
@Mixin(ServerPlayerInteractionManager.class)
abstract class ServerPlayerInteractionManagerMixin
{
	@Unique
	private Block adventureChests$clickedBlock;

	@Unique
	private Block adventureChests$adjacentBlock;

	@Inject(method = "interactBlock", at = @At("HEAD"))
	private void adventureChests$beforeInteraction(ServerPlayerEntity player, World world, ItemStack stack, Hand hand, BlockHitResult hitResult, CallbackInfoReturnable<ActionResult> callbackInfo)
	{
		this.adventureChests$clickedBlock = null;
		this.adventureChests$adjacentBlock = null;
		try
		{
			this.adventureChests$clickedBlock = world.getBlockState(hitResult.getBlockPos()).getBlock();
			this.adventureChests$adjacentBlock = world.getBlockState(hitResult.getBlockPos().offset(hitResult.getSide())).getBlock();
		}
		catch (Throwable ignored)
		{
		}
	}

	@Inject(method = "interactBlock", at = @At("RETURN"))
	private void adventureChests$afterInteraction(ServerPlayerEntity player, World world, ItemStack stack, Hand hand, BlockHitResult hitResult, CallbackInfoReturnable<ActionResult> callbackInfo)
	{
		try
		{
			Block clickedAfter = world.getBlockState(hitResult.getBlockPos()).getBlock();
			Block adjacentAfter = world.getBlockState(hitResult.getBlockPos().offset(hitResult.getSide())).getBlock();
			if (this.adventureChests$clickedBlock != null && clickedAfter != this.adventureChests$clickedBlock)
			{
				AdventureEvents.placed(world, hitResult.getBlockPos());
			}
			if (this.adventureChests$adjacentBlock != null && adjacentAfter != this.adventureChests$adjacentBlock)
			{
				AdventureEvents.placed(world, hitResult.getBlockPos().offset(hitResult.getSide()));
			}
		}
		catch (Throwable ignored)
		{
		}
	}
}
