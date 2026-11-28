package adventurechests;

import net.minecraft.entity.ai.goal.AvoidSunlightGoal;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.ZombieEntity;

public final class UndeadDaylight
{
	private UndeadDaylight()
	{
	}

	public interface AppliedToMobs
	{
	}

	public interface AppliedToSunlightGoal
	{
	}

	public static boolean isAppliedToMobs()
	{
		return AppliedToMobs.class.isAssignableFrom(MobEntity.class);
	}

	public static boolean isAppliedToSunlightGoal()
	{
		return AppliedToSunlightGoal.class.isAssignableFrom(AvoidSunlightGoal.class);
	}

	public static boolean ignoresDaylight(MobEntity mob)
	{
		return (mob instanceof ZombieEntity || mob instanceof AbstractSkeletonEntity) && InstanceTemplates.isAdventure(mob.getWorld());
	}
}
