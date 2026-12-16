package adventurechests;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class InstanceTemplates
{
        static final long GRACE_TICKS = 100;

        private static final Map<String, Instance> INSTANCES = new ConcurrentHashMap<>();
        private static final Set<String> UNKNOWN = ConcurrentHashMap.newKeySet();

        private InstanceTemplates()
        {
        }

        static void started(String data)
        {
                String instanceId;
                Instance instance;
                try
                {
                        JsonObject notification = JsonParser.parseString(data).getAsJsonObject();
                        instanceId = notification.get("instanceId").getAsString();
                        instance = new Instance(notification.get("buildplateId").getAsString(), notification.get("type").getAsString());
                }
                catch (RuntimeException exception)
                {
                        AdventureChests.LOGGER.warn("Ignoring a started event without an instance, template and type: {}", exception.toString());
                        return;
                }

                INSTANCES.put(instanceId, instance);
                if (instance.isAdventure() && !instance.hasCanonicalTemplate())
                {
                        AdventureChests.LOGGER.warn("Instance {} started as {} from template {}, which is not a UUID in canonical form, so it gets no rules", instanceId, instance.type, instance.templateId);
                }
                else
                {
                        AdventureChests.LOGGER.info("Instance {} started as {} from template {}", instanceId, instance.type, instance.templateId);
                }
        }

        static void ready(String instanceId)
        {
                if (!INSTANCES.containsKey(instanceId))
                {
                        missed(instanceId);
                }
        }

        static void stopped(String instanceId)
        {
                INSTANCES.remove(instanceId);
                UNKNOWN.remove(instanceId);
                AdventureEvents.forget(instanceId);
        }

        public static boolean isAdventure(Level level)
        {
                String instanceId = ChestBlocks.getInstanceId(level);
                return instanceId != null && isAdventure(instanceId);
        }

        static boolean isAdventure(String instanceId)
        {
                Instance instance = known(instanceId);
                return instance != null && instance.isAdventure();
        }

        @Nullable
        static Instance ticked(String instanceId, long ticks)
        {
                Instance instance = known(instanceId);
                if (instance == null && ticks > GRACE_TICKS)
                {
                        missed(instanceId);
                }
                return instance;
        }

        static void sweep(Set<String> dimensions, long tick)
        {
                for (Map.Entry<String, Instance> entry : INSTANCES.entrySet())
                {
                        Instance instance = entry.getValue();
                        if (dimensions.contains(entry.getKey()))
                        {
                                instance.existed = true;
                                instance.goneSince = -1;
                        }
                        else if (instance.existed && instance.goneSince < 0)
                        {
                                instance.goneSince = tick;
                        }
                        else if (instance.existed && tick - instance.goneSince >= GRACE_TICKS && INSTANCES.remove(entry.getKey(), instance))
                        {
                                AdventureChests.LOGGER.info("Instance {} has been gone for {} ticks without a stopped event, forgetting it", entry.getKey(), tick - instance.goneSince);
                        }
                }
        }

        static void gone(String instanceId)
        {
                UNKNOWN.remove(instanceId);
        }

        static boolean isCanonical(String templateId)
        {
                try
                {
                        return UUID.fromString(templateId).toString().equals(templateId);
                }
                catch (IllegalArgumentException exception)
                {
                        return false;
                }
        }

        @Nullable
        private static Instance known(String instanceId)
        {
                return UNKNOWN.contains(instanceId) ? null : INSTANCES.get(instanceId);
        }

        private static void missed(String instanceId)
        {
                if (UNKNOWN.add(instanceId))
                {
                        AdventureChests.LOGGER.warn("No started event was seen for instance {}, it gets no rules and its zombies and skeletons behave as in vanilla", instanceId);
                }
        }

        static final class Instance
        {
                final String templateId;
                final String type;

                boolean existed = false;
                long goneSince = -1;

                Instance(String templateId, String type)
                {
                        this.templateId = templateId;
                        this.type = type;
                }

                boolean isAdventure()
                {
                        return this.type.equals("ENCOUNTER") || this.type.equals("PLAYER_ADVENTURE");
                }

                boolean hasCanonicalTemplate()
                {
                        return isCanonical(this.templateId);
                }
        }
}
