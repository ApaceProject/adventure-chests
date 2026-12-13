package adventurechests;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The creator's latched player events (see AdventureDefinition.Events): what
 * players did inside instance dimensions. Four recorders — blocks mined,
 * blocks placed, blocks used, mobs killed — each an append-only set per
 * instance, so a recorded fact stays true for the instance's whole life.
 * The rule engine reads them through the World adapter (InstanceRules).
 *
 * <p>Blocks are placed by comparing the world before and after one block
 * interaction (ServerPlayerInteractionManagerMixin); mobs die through
 * LivingEntityMixin (both in this package's mixin package, which calls back
 * here — hence public).
 *
 * <p>Everything is recorded on the server thread (the events fire there) and
 * read on the server thread (the rules tick there); the maps are concurrent
 * anyway because instances stop from the event bus thread.
 */
public final class AdventureEvents
{
        private static final Map<String, Set<String>> MINED = new ConcurrentHashMap<>();
        private static final Map<String, Set<String>> PLACED = new ConcurrentHashMap<>();
        private static final Map<String, Set<String>> USED = new ConcurrentHashMap<>();
        private static final Map<String, Set<String>> KILLED = new ConcurrentHashMap<>();

        private AdventureEvents()
        {
        }

        static void register()
        {
                PlayerBlockBreakEvents.AFTER.register(AdventureEvents::onBlockBroken);
                UseBlockCallback.EVENT.register(AdventureEvents::onBlockUsed);
                ServerLifecycleEvents.SERVER_STOPPED.register(server -> clear());
        }

        /** Called by LivingEntityMixin when a mob dies in an instance dimension. */
        public static void killed(net.minecraft.server.world.ServerWorld world, net.minecraft.entity.mob.MobEntity mob)
        {
                String instanceId = ChestBlocks.getInstanceId(world);
                if (instanceId != null)
                {
                        KILLED.computeIfAbsent(instanceId, id -> ConcurrentHashMap.newKeySet()).add(mob.getUuid().toString());
                }
        }

        private static void onBlockBroken(World world, net.minecraft.entity.player.PlayerEntity player, BlockPos pos, net.minecraft.block.BlockState state, @Nullable net.minecraft.block.entity.BlockEntity blockEntity)
        {
                String instanceId = ChestBlocks.getInstanceId(world);
                if (instanceId != null)
                {
                        MINED.computeIfAbsent(instanceId, id -> ConcurrentHashMap.newKeySet()).add(key(pos));
                }
        }

        private static ActionResult onBlockUsed(net.minecraft.entity.player.PlayerEntity player, World world, net.minecraft.util.Hand hand, net.minecraft.util.hit.BlockHitResult hitResult)
        {
                String instanceId = ChestBlocks.getInstanceId(world);
                if (instanceId != null)
                {
                        USED.computeIfAbsent(instanceId, id -> ConcurrentHashMap.newKeySet()).add(key(hitResult.getBlockPos()));
                }
                return ActionResult.PASS;
        }

        private static void onEntityDeath(net.minecraft.entity.LivingEntity entity, net.minecraft.server.world.ServerWorld world)
        {
                if (entity instanceof net.minecraft.entity.mob.MobEntity mob)
                {
                        killed(world, mob);
                }
        }

        /** Called by ServerPlayerInteractionManagerMixin when a block was placed in an instance dimension. */
        public static void placed(World world, BlockPos pos)
        {
                String instanceId = ChestBlocks.getInstanceId(world);
                if (instanceId != null)
                {
                        PLACED.computeIfAbsent(instanceId, id -> ConcurrentHashMap.newKeySet()).add(key(pos));
                }
        }

        static boolean wasMined(String instanceId, AdventureDefinition.Cell cell)
        {
                return MINED.getOrDefault(instanceId, Set.of()).contains(key(cell));
        }

        static boolean wasPlaced(String instanceId, AdventureDefinition.Cell cell)
        {
                return PLACED.getOrDefault(instanceId, Set.of()).contains(key(cell));
        }

        static boolean wasUsed(String instanceId, AdventureDefinition.Cell cell)
        {
                return USED.getOrDefault(instanceId, Set.of()).contains(key(cell));
        }

        static boolean wasKilled(String instanceId, String mobId)
        {
                return KILLED.getOrDefault(instanceId, Set.of()).contains(mobId);
        }

        static void forget(String instanceId)
        {
                MINED.remove(instanceId);
                PLACED.remove(instanceId);
                USED.remove(instanceId);
                KILLED.remove(instanceId);
        }

        private static void clear()
        {
                MINED.clear();
                PLACED.clear();
                USED.clear();
                KILLED.clear();
        }

        private static String key(BlockPos pos)
        {
                return pos.getX() + " " + pos.getY() + " " + pos.getZ();
        }

        private static String key(AdventureDefinition.Cell cell)
        {
                return cell.x() + " " + cell.y() + " " + cell.z();
        }
}
