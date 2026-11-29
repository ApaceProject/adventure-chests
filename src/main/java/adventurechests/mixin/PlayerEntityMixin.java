package adventurechests.mixin;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import adventurechests.Eating;

@Mixin(PlayerEntity.class)
abstract class PlayerEntityMixin implements Eating.Applied
{
	@Inject(method = "eatFood(Lnet/minecraft/world/World;Lnet/minecraft/item/ItemStack;)Lnet/minecraft/item/ItemStack;", at = @At("HEAD"), require = 1)
	private void adventureChests$countMeal(World world, ItemStack stack, CallbackInfoReturnable<ItemStack> callbackInfo)
	{
		try
		{
			Eating.ate(world);
		}
		catch (Throwable ignored)
		{
		}
	}

	@Inject(method = "canConsume(Z)Z", at = @At("HEAD"), cancellable = true, require = 1)
	private void adventureChests$eatAtAnyHealth(boolean ignoreHunger, CallbackInfoReturnable<Boolean> callbackInfo)
	{
		try
		{
			if (Eating.eatsAtAnyHealth((PlayerEntity) (Object) this))
			{
				callbackInfo.setReturnValue(true);
			}
		}
		catch (Throwable ignored)
		{
		}
	}
}
