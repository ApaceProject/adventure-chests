package adventurechests.mixin;

import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import adventurechests.UndeadDaylight;

@Mixin(Mob.class)
abstract class MobMixin implements UndeadDaylight.AppliedToMobs
{
        @Inject(method = "isSunBurnTick()Z", at = @At("HEAD"), cancellable = true, require = 1)
        private void adventureChests$ignoreDaylightInAdventures(CallbackInfoReturnable<Boolean> callbackInfo)
        {
                try
                {
                        if (UndeadDaylight.ignoresDaylight((Mob) (Object) this))
                        {
                                callbackInfo.setReturnValue(false);
                        }
                }
                catch (Throwable ignored)
                {
                }
        }
}
