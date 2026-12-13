package adventurechests.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.world.ServerWorld;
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
        @Inject(method = "onDeath", at = @At("TAIL"))
        private void adventureChests$recordMobDeath(DamageSource source, CallbackInfo callbackInfo)
        {
                try
                {
                        LivingEntity entity = (LivingEntity) (Object) this;
                        if (entity instanceof MobEntity mob && mob.getWorld() instanceof ServerWorld world)
                        {
                                AdventureEvents.killed(world, mob);
                        }
                }
                catch (Throwable ignored)
                {
                }
        }
}
