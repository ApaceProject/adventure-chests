package adventurechests;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

public final class Eating
{
	private Eating()
	{
	}

	public interface Applied
	{
	}

	public static boolean isApplied()
	{
		return Applied.class.isAssignableFrom(PlayerEntity.class);
	}

	public static boolean eatsAtAnyHealth(PlayerEntity player)
	{
		return InstanceRules.waitsForMeal(player.getWorld());
	}

	public static void ate(World world)
	{
		if (!world.isClient)
		{
			InstanceRules.ate(world);
		}
	}
}
