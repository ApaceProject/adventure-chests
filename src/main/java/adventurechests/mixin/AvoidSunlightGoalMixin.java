package adventurechests.mixin;

import net.minecraft.entity.ai.goal.AvoidSunlightGoal;
import net.minecraft.entity.mob.PathAwareEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import adventurechests.UndeadDaylight;

@Mixin(AvoidSunlightGoal.class)
abstract class AvoidSunlightGoalMixin implements UndeadDaylight.AppliedToSunlightGoal
{
	@Shadow
	@Final
	private PathAwareEntity mob;

	@Inject(method = "canStart()Z", at = @At("HEAD"), cancellable = true, require = 1)
	private void adventureChests$walkInSunlightInAdventures(CallbackInfoReturnable<Boolean> callbackInfo)
	{
		try
		{
			if (UndeadDaylight.ignoresDaylight(this.mob))
			{
				callbackInfo.setReturnValue(false);
			}
		}
		catch (Throwable ignored)
		{
		}
	}
}
