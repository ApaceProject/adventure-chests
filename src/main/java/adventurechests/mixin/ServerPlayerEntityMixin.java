package adventurechests.mixin;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import adventurechests.InstanceGameMode;
import adventurechests.StaleDeath;

@Mixin(ServerPlayerEntity.class)
abstract class ServerPlayerEntityMixin implements InstanceGameMode.AppliedAtLogin
{
	@Inject(method = "setGameMode(Lnet/minecraft/nbt/NbtCompound;)V", at = @At("TAIL"), require = 1)
	private void adventureChests$useGameModeOfInstance(NbtCompound nbt, CallbackInfo callbackInfo)
	{
		InstanceGameMode.applyAtLogin((ServerPlayerEntity) (Object) this);
		StaleDeath.clearAtLogin((ServerPlayerEntity) (Object) this);
	}
}
