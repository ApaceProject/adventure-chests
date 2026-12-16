package adventurechests.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import adventurechests.AdventureEvents;

/**
 * Records mob deaths for the creator's latched mobKilled condition (see
 * AdventureDefinition.Events). Fabric's entity-events API is not on this
 * server, so the death is taken straight from LivingEntity#die.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin
{
        @Inject(method = "die(Lnet/minecraft/world/damagesource/DamageSource;)V", at = @At("TAIL"))
        private void adventureChests$recordMobDeath(DamageSource source, CallbackInfo callbackInfo)
        {
                try
                {
                        LivingEntity entity = (LivingEntity) (Object) this;
                        if (entity instanceof Mob mob && mob.level() instanceof ServerLevel level)
                        {
                                AdventureEvents.killed(level, mob);
                        }
                }
                catch (Throwable ignored)
                {
                }
        }
}
