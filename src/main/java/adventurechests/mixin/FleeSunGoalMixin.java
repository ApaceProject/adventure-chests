package adventurechests.mixin;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FleeSunGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import adventurechests.UndeadDaylight;

@Mixin(FleeSunGoal.class)
abstract class FleeSunGoalMixin implements UndeadDaylight.AppliedToSunlightGoal
{
        @Shadow
        @Final
        protected PathfinderMob mob;

        @Inject(method = "canUse()Z", at = @At("HEAD"), cancellable = true, require = 1)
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
