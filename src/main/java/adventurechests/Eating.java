package adventurechests;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;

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
                return Applied.class.isAssignableFrom(Player.class) && Applied.class.isAssignableFrom(Consumable.class);
        }

        public static boolean eatsAtAnyHealth(Player player)
        {
                return InstanceRules.waitsForMeal(player.level());
        }

        public static void ate(Level level)
        {
                if (!level.isClientSide())
                {
                        InstanceRules.ate(level);
                }
        }
}
