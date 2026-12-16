package adventurechests.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import adventurechests.InstanceGameMode;
import adventurechests.StaleDeath;

/** The tail of reading the saved player data — in 1.20.4 the game mode was
 * restored in ServerPlayerEntity.setGameMode(NbtCompound); 26.3 reads it as
 * part of readAdditionalSaveData, which carries playerGameType. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin implements InstanceGameMode.AppliedAtLogin
{
        @Inject(method = "readAdditionalSaveData(Lnet/minecraft/world/level/storage/ValueInput;)V", at = @At("TAIL"), require = 1)
        private void adventureChests$useGameModeOfInstance(ValueInput input, CallbackInfo callbackInfo)
        {
                InstanceGameMode.applyAtLogin((ServerPlayer) (Object) this);
                StaleDeath.clearAtLogin((ServerPlayer) (Object) this);
        }
}
