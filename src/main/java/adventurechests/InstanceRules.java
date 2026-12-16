package adventurechests;

import adventurechests.AdventureDefinition.Cell;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

final class InstanceRules
{
        private static final String INDEX = "index.json";
        private static final String SUFFIX = ".json";
        private static final String BUNDLED = "/adventure_chests/definitions/";

        private static final Map<String, Dimension> DIMENSIONS = new HashMap<>();

        private static Path folder;
        private static long serverTicks = 0;
        private static boolean worldTickFailed = false;
        private static boolean serverTickFailed = false;

        private InstanceRules()
        {
        }

        static void start(Path folder)
        {
                InstanceRules.folder = folder.toAbsolutePath().normalize();
                logFolder();
                ServerTickEvents.END_LEVEL_TICK.register(InstanceRules::onWorldTick);
                ServerTickEvents.END_SERVER_TICK.register(InstanceRules::onServerTick);
        }

        private static void logFolder()
        {
                try
                {
                        int definitions = 0;
                        if (Files.isDirectory(folder))
                        {
                                try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*" + SUFFIX))
                                {
                                        for (Path file : files)
                                        {
                                                String name = file.getFileName().toString();
                                                if (InstanceTemplates.isCanonical(name.substring(0, name.length() - SUFFIX.length())))
                                                {
                                                        definitions++;
                                                }
                                        }
                                }
                        }

                        try
                        {
                                AdventureDefinition.Index index = readIndex();
                                if (index != null)
                                {
                                        AdventureChests.LOGGER.info("Adventure definitions: {} in {}, index from manifest.json {}", definitions, folder, index.manifestSha1());
                                }
                                else
                                {
                                        AdventureChests.LOGGER.info("Adventure definitions: {} in {}, no index", definitions, folder);
                                }
                        }
                        catch (AdventureDefinition.Invalid exception)
                        {
                                AdventureChests.LOGGER.warn("Adventure definitions: {} in {}, the index cannot be read: {}", definitions, folder, exception.getMessage());
                        }
                }
                catch (IOException exception)
                {
                        AdventureChests.LOGGER.warn("Adventure definitions: {} cannot be read: {}", folder, exception.toString());
                }
        }

        @Nullable
        private static AdventureDefinition.Index readIndex() throws IOException, AdventureDefinition.Invalid
        {
                try
                {
                        return AdventureDefinition.Index.parse(Files.readString(folder.resolve(INDEX), StandardCharsets.UTF_8));
                }
                catch (NoSuchFileException exception)
                {
                        return null;
                }
        }

        private static void onWorldTick(ServerLevel level)
        {
                try
                {
                        String instanceId = ChestBlocks.getInstanceId(level);
                        if (instanceId == null)
                        {
                                return;
                        }

                        Dimension dimension = DIMENSIONS.computeIfAbsent(instanceId, id -> new Dimension(level));
                        dimension.ticks++;
                        InstanceTemplates.Instance instance = InstanceTemplates.ticked(instanceId, dimension.ticks);
                        if (instance == null)
                        {
                                dimension.rules = null;
                                return;
                        }
                        if (!dimension.loaded)
                        {
                                dimension.loaded = true;
                                dimension.instanceId = instanceId;
                                dimension.rules = load(instanceId, instance, level);
                        }
                        if (dimension.rules == null)
                        {
                                return;
                        }

                        try
                        {
                                dimension.rules.tick(dimension.ticks, dimension);
                        }
                        catch (Throwable throwable)
                        {
                                dimension.rules = null;
                                AdventureChests.LOGGER.error("The rules of instance {} failed and are off: {}", instanceId, throwable.toString());
                        }
                }
                catch (Throwable throwable)
                {
                        if (!worldTickFailed)
                        {
                                worldTickFailed = true;
                                AdventureChests.LOGGER.error("Could not follow the rules of an instance dimension", throwable);
                        }
                }
        }

        static boolean waitsForMeal(net.minecraft.world.level.Level level)
        {
                String instanceId = ChestBlocks.getInstanceId(level);
                Dimension dimension = instanceId == null ? null : DIMENSIONS.get(instanceId);
                return dimension != null && dimension.rules != null && dimension.rules.waitsForMeal();
        }

        static void ate(net.minecraft.world.level.Level level)
        {
                String instanceId = ChestBlocks.getInstanceId(level);
                Dimension dimension = instanceId == null ? null : DIMENSIONS.get(instanceId);
                if (dimension != null)
                {
                        dimension.eaten++;
                        AdventureChests.LOGGER.info("A player ate in instance {}, meals so far {}", instanceId, dimension.eaten);
                }
        }

        private static void onServerTick(MinecraftServer server)
        {
                try
                {
                        serverTicks++;
                        Iterator<Map.Entry<String, Dimension>> iterator = DIMENSIONS.entrySet().iterator();
                        while (iterator.hasNext())
                        {
                                Map.Entry<String, Dimension> entry = iterator.next();
                                if (server.getLevel(entry.getValue().level.dimension()) == null)
                                {
                                        iterator.remove();
                                        AdventureEvents.forget(entry.getKey());
                                        InstanceTemplates.gone(entry.getKey());
                                }
                        }
                        InstanceTemplates.sweep(DIMENSIONS.keySet(), serverTicks);
                }
                catch (Throwable throwable)
                {
                        if (!serverTickFailed)
                        {
                                serverTickFailed = true;
                                AdventureChests.LOGGER.error("Could not look for instance dimensions that are gone", throwable);
                        }
                }
        }

        @Nullable
        private static AdventureRules<BlockState> load(String instanceId, InstanceTemplates.Instance instance, ServerLevel level)
        {
                Path file = folder.resolve(instance.templateId + SUFFIX);
                boolean configDefinition = Files.isReadable(file);

                // The original Earth adventures (encounter instances) and the
                // Apace Creator Mod's adventure plates: the latter are PLAY
                // and PLAYER_ADVENTURE instances of a buildplate whose
                // .buildplate carried an adventure.json — the buildplate
                // launcher copies it into the config folder named for the
                // buildplate id, so its presence is the signal that this
                // plate is an adventure.
                if ((!instance.isAdventure() && !configDefinition) || !instance.hasCanonicalTemplate())
                {
                        return null;
                }

                String source = file.toString();
                String json;
                if (configDefinition)
                {
                        try
                        {
                                json = Files.readString(file, StandardCharsets.UTF_8);
                        }
                        catch (IOException exception)
                        {
                                AdventureChests.LOGGER.error("Refused the definition {} for instance {}: {}; it runs without rules", file, instanceId, exception.toString());
                                return null;
                        }
                }
                else
                {
                        json = bundled(instance.templateId);
                        if (json == null)
                        {
                                if (needsDefinition(instance.templateId))
                                {
                                        AdventureChests.LOGGER.error("Instance {} is an adventure from template {}, which needs a definition, and {} is not there; it runs without rules", instanceId, instance.templateId, file);
                                }
                                return null;
                        }
                        source = "the jar resource " + BUNDLED + instance.templateId + SUFFIX;
                }

                try
                {
                        AdventureDefinition<BlockState> definition = AdventureDefinition.parse(json, instance.templateId, new Resolver(level));
                        AdventureChests.LOGGER.info("Loaded the definition of {} from {} for instance {}, rules {}", definition.name, source, instanceId, definition.rules.stream().map(AdventureDefinition.Rule::id).toList());
                        return new AdventureRules<>(instanceId, definition);
                }
                catch (AdventureDefinition.Invalid engineInvalid)
                {
                        // The creator's adventure.json is not this engine's
                        // definition format — try it as the creator's.
                        try
                        {
                                AdventureDefinition<BlockState> definition = AdventureDefinition.parseCreator(json, instance.templateId, new Resolver(level));
                                AdventureChests.LOGGER.info("Loaded the creator adventure {} (rarity {}) from {} for instance {}, rules {}", definition.name, definition.chest == null ? "-" : definition.chest.carrier(), source, instanceId, definition.rules.stream().map(AdventureDefinition.Rule::id).toList());
                                return new AdventureRules<>(instanceId, definition);
                        }
                        catch (AdventureDefinition.Invalid creatorInvalid)
                        {
                                AdventureChests.LOGGER.error("Refused the definition {} for instance {}: {}; it runs without rules", source, instanceId, engineInvalid.getMessage());
                                AdventureChests.LOGGER.error("... and as a creator adventure: {}", creatorInvalid.getMessage());
                                return null;
                        }
                }
        }

        @Nullable
        private static String bundled(String templateId)
        {
                try (InputStream stream = InstanceRules.class.getResourceAsStream(BUNDLED + templateId + SUFFIX))
                {
                        return stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                }
                catch (IOException exception)
                {
                        AdventureChests.LOGGER.error("Could not read the definition of template {} that comes with the mod: {}", templateId, exception.toString());
                        return null;
                }
        }

        private static boolean needsDefinition(String templateId)
        {
                try
                {
                        AdventureDefinition.Index index = readIndex();
                        return index != null && index.needsDefinition().getOrDefault(templateId, false);
                }
                catch (IOException | AdventureDefinition.Invalid exception)
                {
                        return false;
                }
        }

        private record Resolver(ServerLevel level) implements AdventureDefinition.Resolver<BlockState>
        {
                @Override
                public Predicate<BlockState> test(String state)
                {
                        BlockStateParser.BlockResult result = parse(state);
                        Block block = result.blockState().getBlock();
                        List<Map.Entry<Property<?>, Comparable<?>>> properties = List.copyOf(result.properties().entrySet());
                        return held ->
                        {
                                if (!held.is(block))
                                {
                                        return false;
                                }
                                for (Map.Entry<Property<?>, Comparable<?>> property : properties)
                                {
                                        if (!property.getValue().equals(held.getValue(property.getKey())))
                                        {
                                                return false;
                                        }
                                }
                                return true;
                        };
                }

                @Override
                public BlockState carrier(String state)
                {
                        BlockState carrier = parse(state).blockState();
                        if (!ChestBlocks.isChest(carrier))
                        {
                                throw new IllegalArgumentException(state + " is not one of the chest blocks");
                        }
                        return carrier;
                }

                @Override
                public BlockState plain(String state)
                {
                        BlockState plain = parse(state).blockState();
                        if (ChestBlocks.isChest(plain))
                        {
                                throw new IllegalArgumentException(state + " is one of the chest blocks");
                        }
                        return plain;
                }

                @Override
                public boolean inWorld(Cell cell)
                {
                        return this.level.isInWorldBounds(new BlockPos(cell.x(), cell.y(), cell.z()));
                }

                @Override
                public void sound(String id)
                {
                        Identifier identifier = Identifier.tryParse(id);
                        if (identifier == null || !BuiltInRegistries.SOUND_EVENT.containsKey(identifier))
                        {
                                throw new IllegalArgumentException("Unknown sound event '" + id + "'");
                        }
                }

                @Override
                public void entity(String id)
                {
                        Identifier identifier = Identifier.tryParse(id);
                        if (identifier == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(identifier))
                        {
                                throw new IllegalArgumentException("Unknown entity type '" + id + "'");
                        }
                }

                private static BlockStateParser.BlockResult parse(String state)
                {
                        StringReader reader = new StringReader(state);
                        try
                        {
                                BlockStateParser.BlockResult result = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, reader, false);
                                if (reader.canRead())
                                {
                                        throw new IllegalArgumentException("unexpected " + reader.getRemaining() + " after the block state in " + state);
                                }
                                return result;
                        }
                        catch (CommandSyntaxException exception)
                        {
                                throw new IllegalArgumentException(exception.getRawMessage().getString() + " in " + state);
                        }
                }
        }

        private static final class Dimension implements AdventureRules.World<BlockState>
        {
                final ServerLevel level;
                long ticks = 0;
                int eaten = 0;
                boolean loaded = false;
                String instanceId = "";
                @Nullable
                AdventureRules<BlockState> rules = null;

                Dimension(ServerLevel level)
                {
                        this.level = level;
                }

                @Override
                public int eaten()
                {
                        return this.eaten;
                }

                @Override
                public boolean playerPresent()
                {
                        return !this.level.players().isEmpty();
                }

                @Override
                public boolean wasMined(Cell cell)
                {
                        return AdventureEvents.wasMined(this.instanceId, cell);
                }

                @Override
                public boolean wasPlaced(Cell cell)
                {
                        return AdventureEvents.wasPlaced(this.instanceId, cell);
                }

                @Override
                public boolean wasUsed(Cell cell)
                {
                        return AdventureEvents.wasUsed(this.instanceId, cell);
                }

                @Override
                public boolean wasKilled(String mobId)
                {
                        return AdventureEvents.wasKilled(this.instanceId, mobId);
                }

                @Override
                public void playSoundToAll(String id, float volume, float pitch)
                {
                        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.tryParse(id));
                        for (net.minecraft.server.level.ServerPlayer player : this.level.players())
                        {
                                this.level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.BLOCKS, volume, pitch);
                        }
                }

                @Override
                public void message(String text)
                {
                        net.minecraft.network.chat.Component line = net.minecraft.network.chat.Component.literal(text);
                        for (net.minecraft.server.level.ServerPlayer player : this.level.players())
                        {
                                player.sendSystemMessage(line);
                        }
                        AdventureChests.LOGGER.info("Adventure message in instance {}: {}", this.instanceId, text);
                }

                @Override
                public boolean isLoaded(Cell cell)
                {
                        return this.level.getChunkSource().getChunkNow(cell.x() >> 4, cell.z() >> 4) != null;
                }

                @Override
                public BlockState get(Cell cell)
                {
                        return this.level.getBlockState(new BlockPos(cell.x(), cell.y(), cell.z()));
                }

                @Override
                public boolean isChest(BlockState state)
                {
                        return ChestBlocks.isChest(state);
                }

                @Override
                public Optional<List<AdventureDefinition.Mob>> hostiles()
                {
                        if (this.level.players().isEmpty())
                        {
                                return Optional.empty();
                        }
                        List<AdventureDefinition.Mob> hostiles = new ArrayList<>();
                        for (Entity entity : this.level.getAllEntities())
                        {
                                if (entity instanceof Monster && entity.isAlive())
                                {
                                        BlockPos pos = entity.blockPosition();
                                        hostiles.add(new AdventureDefinition.Mob(entity.getUUID(), new Cell(pos.getX(), pos.getY(), pos.getZ())));
                                }
                        }
                        return Optional.of(hostiles);
                }

                @Override
                public void playSound(String id, double x, double y, double z, float volume, float pitch)
                {
                        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.tryParse(id));
                        this.level.playSound(null, x, y, z, sound, SoundSource.BLOCKS, volume, pitch);
                }

                @Override
                public void summon(String id, double x, double y, double z)
                {
                        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.tryParse(id));
                        Entity entity = type.create(this.level, EntitySpawnReason.EVENT);
                        if (entity == null)
                        {
                                throw new IllegalStateException(id + " cannot be created");
                        }
                        entity.snapTo(x, y, z, 0.0F, 0.0F);
                        if (entity instanceof Mob mob)
                        {
                                mob.finalizeSpawn(this.level, this.level.getCurrentDifficultyAt(mob.blockPosition()), EntitySpawnReason.EVENT, null);
                                mob.setPersistenceRequired();
                        }
                        if (!this.level.tryAddFreshEntityWithPassengers(entity))
                        {
                                throw new IllegalStateException("the world would not take " + id + " at " + x + " " + y + " " + z);
                        }
                }

                @Override
                public void set(Cell cell, BlockState state)
                {
                        BlockPos pos = new BlockPos(cell.x(), cell.y(), cell.z());
                        this.level.setBlock(pos, state, Block.UPDATE_ALL, Block.UPDATE_LIMIT);
                        BlockState held = this.level.getBlockState(pos);
                        if (held != state)
                        {
                                throw new IllegalStateException("the cell holds " + BlockStateParser.serialize(held) + " after the set");
                        }
                }
        }
}
