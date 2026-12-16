package adventurechests.mixin;

import net.minecraft.world.level.GameType;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ServerPlayerGameMode.class)
public interface ServerPlayerGameModeInvoker
{
        @Invoker("setGameModeForPlayer")
        void adventureChests$setGameMode(GameType gameType, @Nullable GameType previousGameType);
}
