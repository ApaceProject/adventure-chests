package adventurechests;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.GameMode;
import net.minecraft.world.level.ServerWorldProperties;
import org.jetbrains.annotations.Nullable;

import adventurechests.mixin.ServerPlayerInteractionManagerInvoker;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;

public final class InstanceGameMode
{
	private static final String PLAYER_PLACEMENT_MANAGER = "micheal65536.fountain.fabric.core.PlayerPlacementManager";
	private static final String RUNTIME_WORLD_MANAGER = "micheal65536.fountain.fabric.core.RuntimeWorldManager";

	private static volatile boolean lookedUp = false;
	private static Map<UUID, String> playerInstances = null;
	private static Object runtimeWorldManager = null;
	private static Method getWorld = null;

	private InstanceGameMode()
	{
	}

	public interface AppliedAtLogin
	{
	}

	public static boolean isApplied()
	{
		return AppliedAtLogin.class.isAssignableFrom(ServerPlayerEntity.class);
	}

	public static void applyAtLogin(ServerPlayerEntity player)
	{
		try
		{
			String name = player.getGameProfile().getName();
			String instanceId = boundInstance(player.getUuid());
			if (instanceId == null)
			{
				AdventureChests.LOGGER.warn("{} logs in without being bound to an instance, the game mode is left as {}", name, player.interactionManager.getGameMode().getName());
				return;
			}

			GameMode gameMode = gameModeOf(instanceId);
			if (gameMode == null)
			{
				AdventureChests.LOGGER.warn("{} logs in to instance {}, which has no game mode, the game mode is left as {}", name, instanceId, player.interactionManager.getGameMode().getName());
				return;
			}

			GameMode saved = player.interactionManager.getGameMode();
			if (saved != gameMode)
			{
				((ServerPlayerInteractionManagerInvoker) player.interactionManager).adventureChests$setGameMode(gameMode, player.interactionManager.getPreviousGameMode());
			}
			AdventureChests.LOGGER.info("{} logs in to instance {} in {} (saved game mode was {})", name, instanceId, gameMode.getName(), saved.getName());
		}
		catch (Throwable throwable)
		{
			try
			{
				AdventureChests.LOGGER.warn("Could not apply the game mode of an instance at login", throwable);
			}
			catch (Throwable ignored)
			{
			}
		}
	}

	@Nullable
	private static String boundInstance(UUID playerId) throws ReflectiveOperationException
	{
		lookUp();
		return playerInstances == null ? null : playerInstances.get(playerId);
	}

	@Nullable
	private static GameMode gameModeOf(String instanceId) throws ReflectiveOperationException
	{
		lookUp();
		if (getWorld == null)
		{
			return null;
		}

		Object world = getWorld.invoke(runtimeWorldManager, instanceId);
		if (world instanceof ServerWorld serverWorld && serverWorld.getLevelProperties() instanceof ServerWorldProperties properties)
		{
			return properties.getGameMode();
		}
		return null;
	}

	@SuppressWarnings("unchecked")
	private static synchronized void lookUp() throws ReflectiveOperationException
	{
		if (lookedUp)
		{
			return;
		}

		try
		{
			Field field = Class.forName(PLAYER_PLACEMENT_MANAGER).getDeclaredField("playerInstances");
			field.setAccessible(true);
			playerInstances = (Map<UUID, String>) field.get(null);

			Class<?> managerClass = Class.forName(RUNTIME_WORLD_MANAGER);
			runtimeWorldManager = managerClass.getMethod("getInstance").invoke(null);
			getWorld = managerClass.getMethod("getWorld", String.class);
		}
		finally
		{
			lookedUp = true;
		}
	}
}
