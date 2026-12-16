package adventurechests.mixin;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import adventurechests.Eating;

/** The meal count that was PlayerEntity.eatFood in 1.20.4: eating food —
 * the stack has a food component — now finishes in Consumable.onConsume
 * for every living entity, so the count keeps to players and their food. */
@Mixin(Consumable.class)
abstract class ConsumableMixin implements Eating.Applied
{
        @Inject(method = "onConsume(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"), require = 1)
        private void adventureChests$countMeal(Level level, LivingEntity entity, ItemStack stack, CallbackInfoReturnable<ItemStack> callbackInfo)
        {
                try
                {
                        if (entity instanceof Player && stack.has(DataComponents.FOOD))
                        {
                                Eating.ate(level);
                        }
                }
                catch (Throwable ignored)
                {
                }
        }
}
