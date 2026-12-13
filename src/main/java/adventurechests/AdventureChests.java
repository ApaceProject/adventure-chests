package adventurechests;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AdventureChests implements DedicatedServerModInitializer
{
        public static final Logger LOGGER = LoggerFactory.getLogger("adventure_chests");

        @Override
        public void onInitializeServer()
        {
                try
                {
                        if (InstanceGameMode.isApplied())
                        {
                                LOGGER.info("Players log in with the game mode of the instance they are bound to");
                        }
                        else
                        {
                                LOGGER.warn("The login hook is not in place, players keep their saved or default game mode in instances");
                        }
                }
                catch (Throwable throwable)
                {
                        LOGGER.error("Could not check the login hook for the instance game mode", throwable);
                }

                try
                {
                        boolean mobs = UndeadDaylight.isAppliedToMobs();
                        boolean sunlightGoal = UndeadDaylight.isAppliedToSunlightGoal();
                        if (mobs && sunlightGoal)
                        {
                                LOGGER.info("Zombies and skeletons in adventure instances neither burn in daylight nor keep to the shade");
                        }
                        else
                        {
                                LOGGER.warn("The daylight hooks are not all in place (burning: {}, sunlit paths: {}), zombies and skeletons in adventure instances behave as in vanilla where one is missing", mobs, sunlightGoal);
                        }
                }
                catch (Throwable throwable)
                {
                        LOGGER.error("Could not check the daylight hooks", throwable);
                }

                try
                {
                        if (Eating.isApplied())
                        {
                                LOGGER.info("Meals are counted, and players eat at any health in instances whose rules wait for a meal");
                        }
                        else
                        {
                                LOGGER.warn("The eating hooks are not in place, rules that wait for a meal do not fire");
                        }
                }
                catch (Throwable throwable)
                {
                        LOGGER.error("Could not check the eating hooks", throwable);
                }

                try
                {
                        new EventBusSubscriber(FabricLoader.getInstance().getGameDir().resolve("server.properties")).start();
                }
                catch (Throwable throwable)
                {
                        LOGGER.error("Could not start following buildplate instances on the event bus", throwable);
                }

                try
                {
                        if (FabricLoader.getInstance().isModLoaded("fabric-lifecycle-events-v1"))
                        {
                                InstanceRules.start(FabricLoader.getInstance().getConfigDir().resolve("adventure_chests"));
                        }
                        else
                        {
                                LOGGER.warn("Fabric API (fabric-lifecycle-events-v1) is not installed, adventure definitions are not read and no rules run");
                        }
                }
                catch (Throwable throwable)
                {
                        LOGGER.error("Could not start the adventure rules", throwable);
                }

                try
                {
                        if (FabricLoader.getInstance().isModLoaded("fabric-events-interaction-v0"))
                        {
                                AdventureEvents.register();
                                LOGGER.info("Recording mined, placed, used and killed in instance dimensions for the creator's adventure rules");
                        }
                        else
                        {
                                LOGGER.warn("Fabric API (fabric-events-interaction-v0) is not installed, the creator's blockMined/blockUsed conditions never hold");
                        }
                }
                catch (Throwable throwable)
                {
                        LOGGER.error("Could not start recording the creator's player events", throwable);
                }

                try
                {
                        if (!FabricLoader.getInstance().isModLoaded("fabric-events-interaction-v0"))
                        {
                                LOGGER.warn("Fabric API (fabric-events-interaction-v0) is not installed, adventure chests will not be reported");
                                return;
                        }

                        EventBusPublisher publisher = new EventBusPublisher(FabricLoader.getInstance().getGameDir().resolve("server.properties"));
                        publisher.start();
                        ChestBreakListener.register(publisher);
                        LOGGER.info("Reporting broken adventure chests in instance dimensions");
                }
                catch (Throwable throwable)
                {
                        LOGGER.error("Could not register the adventure chest listener", throwable);
                }
        }
}
