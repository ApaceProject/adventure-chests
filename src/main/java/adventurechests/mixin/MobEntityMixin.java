package adventurechests.mixin;

import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import adventurechests.UndeadDaylight;

@Mixin(MobEntity.class)
abstract class MobEntityMixin implements UndeadDaylight.AppliedToMobs
{
	@Inject(method = "isAffectedByDaylight()Z", at = @At("HEAD"), cancellable = true, require = 1)
	private void adventureChests$ignoreDaylightInAdventures(CallbackInfoReturnable<Boolean> callbackInfo)
	{
		try
		{
			if (UndeadDaylight.ignoresDaylight((MobEntity) (Object) this))
			{
				callbackInfo.setReturnValue(false);
			}
		}
		catch (Throwable ignored)
		{
		}
	}
}
