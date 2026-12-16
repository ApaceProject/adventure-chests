package adventurechests;

import net.minecraft.server.level.ServerPlayer;

public final class StaleDeath
{
        private StaleDeath()
        {
        }

        public static void clearAtLogin(ServerPlayer player)
        {
                try
                {
                        int deathTime = player.deathTime;
                        if (deathTime != 0)
                        {
                                player.deathTime = 0;
                                AdventureChests.LOGGER.info("{} logs in with a death time of {} ticks left from an earlier death, it is reset", player.getGameProfile().name(), deathTime);
                        }
                }
                catch (Throwable throwable)
                {
                        try
                        {
                                AdventureChests.LOGGER.warn("Could not reset the death time at login", throwable);
                        }
                        catch (Throwable ignored)
                        {
                        }
                }
        }
}
