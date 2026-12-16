package adventurechests.mixin;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import adventurechests.Eating;

@Mixin(Player.class)
abstract class PlayerMixin implements Eating.Applied
{
        @Inject(method = "canEat(Z)Z", at = @At("HEAD"), cancellable = true, require = 1)
        private void adventureChests$eatAtAnyHealth(boolean ignoreHunger, CallbackInfoReturnable<Boolean> callbackInfo)
        {
                try
                {
                        if (Eating.eatsAtAnyHealth((Player) (Object) this))
                        {
                                callbackInfo.setReturnValue(true);
                        }
                }
                catch (Throwable ignored)
                {
                }
        }
}
