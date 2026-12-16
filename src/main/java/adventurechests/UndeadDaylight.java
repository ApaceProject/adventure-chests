package adventurechests;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FleeSunGoal;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;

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
                return AppliedToMobs.class.isAssignableFrom(Mob.class);
        }

        public static boolean isAppliedToSunlightGoal()
        {
                return AppliedToSunlightGoal.class.isAssignableFrom(FleeSunGoal.class);
        }

        public static boolean ignoresDaylight(Mob mob)
        {
                return (mob instanceof Zombie || mob instanceof AbstractSkeleton) && InstanceTemplates.isAdventure(mob.level());
        }
}
