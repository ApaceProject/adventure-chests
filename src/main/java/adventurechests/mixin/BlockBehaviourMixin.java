package adventurechests.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import adventurechests.ChestBlocks;

import java.util.ArrayList;
import java.util.List;

/** AbstractBlock became BlockBehaviour, and its drop lists come from
 * getDrops(BlockState, LootParams.Builder) now. */
@Mixin(BlockBehaviour.class)
abstract class BlockBehaviourMixin
{
        @Inject(method = "getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/storage/loot/LootParams$Builder;)Ljava/util/List;", at = @At("HEAD"), cancellable = true)
        private void adventureChests$dropNothingForChests(BlockState state, LootParams.Builder builder, CallbackInfoReturnable<List<ItemStack>> callbackInfo)
        {
                try
                {
                        if (ChestBlocks.isChest(state) && ChestBlocks.getInstanceId(builder.getLevel()) != null)
                        {
                                callbackInfo.setReturnValue(new ArrayList<>());
                        }
                }
                catch (Throwable ignored)
                {
                }
        }
}
