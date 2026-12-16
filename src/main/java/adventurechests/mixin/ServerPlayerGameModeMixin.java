package adventurechests.mixin;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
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
@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin
{
        @Unique
        private Block adventureChests$clickedBlock;

        @Unique
        private Block adventureChests$adjacentBlock;

        @Inject(method = "useItemOn", at = @At("HEAD"))
        private void adventureChests$beforeInteraction(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hitResult, CallbackInfoReturnable<InteractionResult> callbackInfo)
        {
                this.adventureChests$clickedBlock = null;
                this.adventureChests$adjacentBlock = null;
                try
                {
                        this.adventureChests$clickedBlock = level.getBlockState(hitResult.getBlockPos()).getBlock();
                        this.adventureChests$adjacentBlock = level.getBlockState(hitResult.getBlockPos().relative(hitResult.getDirection())).getBlock();
                }
                catch (Throwable ignored)
                {
                }
        }

        @Inject(method = "useItemOn", at = @At("RETURN"))
        private void adventureChests$afterInteraction(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hitResult, CallbackInfoReturnable<InteractionResult> callbackInfo)
        {
                try
                {
                        Block clickedAfter = level.getBlockState(hitResult.getBlockPos()).getBlock();
                        Block adjacentAfter = level.getBlockState(hitResult.getBlockPos().relative(hitResult.getDirection())).getBlock();
                        if (this.adventureChests$clickedBlock != null && clickedAfter != this.adventureChests$clickedBlock)
                        {
                                AdventureEvents.placed(level, hitResult.getBlockPos());
                        }
                        if (this.adventureChests$adjacentBlock != null && adjacentAfter != this.adventureChests$adjacentBlock)
                        {
                                AdventureEvents.placed(level, hitResult.getBlockPos().relative(hitResult.getDirection()));
                        }
                }
                catch (Throwable ignored)
                {
                }
        }
}
