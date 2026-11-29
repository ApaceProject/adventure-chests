package adventurechests;

import adventurechests.AdventureDefinition.Cell;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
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
		ServerTickEvents.END_WORLD_TICK.register(InstanceRules::onWorldTick);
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

	private static void onWorldTick(ServerWorld world)
	{
		try
		{
			String instanceId = ChestBlocks.getInstanceId(world);
			if (instanceId == null)
			{
				return;
			}

			Dimension dimension = DIMENSIONS.computeIfAbsent(instanceId, id -> new Dimension(world));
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
				dimension.rules = load(instanceId, instance, world);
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

	static boolean waitsForMeal(net.minecraft.world.World world)
	{
		String instanceId = ChestBlocks.getInstanceId(world);
		Dimension dimension = instanceId == null ? null : DIMENSIONS.get(instanceId);
		return dimension != null && dimension.rules != null && dimension.rules.waitsForMeal();
	}

	static void ate(net.minecraft.world.World world)
	{
		String instanceId = ChestBlocks.getInstanceId(world);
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
				if (server.getWorld(entry.getValue().world.getRegistryKey()) == null)
				{
					iterator.remove();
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
	private static AdventureRules<BlockState> load(String instanceId, InstanceTemplates.Instance instance, ServerWorld world)
	{
		if (!instance.isAdventure() || !instance.hasCanonicalTemplate())
		{
			return null;
		}

		Path file = folder.resolve(instance.templateId + SUFFIX);
		String source = file.toString();
		String json;
		try
		{
			json = Files.readString(file, StandardCharsets.UTF_8);
		}
		catch (NoSuchFileException exception)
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
		catch (IOException exception)
		{
			AdventureChests.LOGGER.error("Refused the definition {} for instance {}: {}; it runs without rules", file, instanceId, exception.toString());
			return null;
		}

		try
		{
			AdventureDefinition<BlockState> definition = AdventureDefinition.parse(json, instance.templateId, new Resolver(world));
			AdventureChests.LOGGER.info("Loaded the definition of {} from {} for instance {}, rules {}", definition.name, source, instanceId, definition.rules.stream().map(AdventureDefinition.Rule::id).toList());
			return new AdventureRules<>(instanceId, definition);
		}
		catch (AdventureDefinition.Invalid exception)
		{
			AdventureChests.LOGGER.error("Refused the definition {} for instance {}: {}; it runs without rules", source, instanceId, exception.getMessage());
			return null;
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

	private record Resolver(ServerWorld world) implements AdventureDefinition.Resolver<BlockState>
	{
		@Override
		public Predicate<BlockState> test(String state)
		{
			BlockArgumentParser.BlockResult result = parse(state);
			Block block = result.blockState().getBlock();
			List<Map.Entry<Property<?>, Comparable<?>>> properties = List.copyOf(result.properties().entrySet());
			return held ->
			{
				if (!held.isOf(block))
				{
					return false;
				}
				for (Map.Entry<Property<?>, Comparable<?>> property : properties)
				{
					if (!property.getValue().equals(held.getEntries().get(property.getKey())))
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
			return this.world.isInBuildLimit(new BlockPos(cell.x(), cell.y(), cell.z()));
		}

		@Override
		public void sound(String id)
		{
			Identifier identifier = Identifier.tryParse(id);
			if (identifier == null || !Registries.SOUND_EVENT.containsId(identifier))
			{
				throw new IllegalArgumentException("Unknown sound event '" + id + "'");
			}
		}

		@Override
		public void entity(String id)
		{
			Identifier identifier = Identifier.tryParse(id);
			if (identifier == null || !Registries.ENTITY_TYPE.containsId(identifier))
			{
				throw new IllegalArgumentException("Unknown entity type '" + id + "'");
			}
		}

		private static BlockArgumentParser.BlockResult parse(String state)
		{
			StringReader reader = new StringReader(state);
			try
			{
				BlockArgumentParser.BlockResult result = BlockArgumentParser.block(Registries.BLOCK.getReadOnlyWrapper(), reader, false);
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
		final ServerWorld world;
		long ticks = 0;
		int eaten = 0;
		boolean loaded = false;
		@Nullable
		AdventureRules<BlockState> rules = null;

		Dimension(ServerWorld world)
		{
			this.world = world;
		}

		@Override
		public int eaten()
		{
			return this.eaten;
		}

		@Override
		public boolean isLoaded(Cell cell)
		{
			return this.world.getChunkManager().getWorldChunk(cell.x() >> 4, cell.z() >> 4) != null;
		}

		@Override
		public BlockState get(Cell cell)
		{
			return this.world.getBlockState(new BlockPos(cell.x(), cell.y(), cell.z()));
		}

		@Override
		public boolean isChest(BlockState state)
		{
			return ChestBlocks.isChest(state);
		}

		@Override
		public Optional<List<AdventureDefinition.Mob>> hostiles()
		{
			if (this.world.getPlayers().isEmpty())
			{
				return Optional.empty();
			}
			List<AdventureDefinition.Mob> hostiles = new ArrayList<>();
			for (Entity entity : this.world.iterateEntities())
			{
				if (entity instanceof Monster && entity.isAlive())
				{
					BlockPos pos = entity.getBlockPos();
					hostiles.add(new AdventureDefinition.Mob(entity.getUuid(), new Cell(pos.getX(), pos.getY(), pos.getZ())));
				}
			}
			return Optional.of(hostiles);
		}

		@Override
		public void playSound(String id, double x, double y, double z, float volume, float pitch)
		{
			SoundEvent sound = Registries.SOUND_EVENT.get(Identifier.tryParse(id));
			this.world.playSound(null, x, y, z, sound, SoundCategory.BLOCKS, volume, pitch);
		}

		@Override
		public void summon(String id, double x, double y, double z)
		{
			EntityType<?> type = Registries.ENTITY_TYPE.get(Identifier.tryParse(id));
			Entity entity = type.create(this.world);
			if (entity == null)
			{
				throw new IllegalStateException(id + " cannot be created");
			}
			entity.refreshPositionAndAngles(x, y, z, 0.0F, 0.0F);
			if (entity instanceof MobEntity mob)
			{
				mob.initialize(this.world, this.world.getLocalDifficulty(mob.getBlockPos()), SpawnReason.EVENT, null, null);
				mob.setPersistent();
			}
			if (!this.world.spawnNewEntityAndPassengers(entity))
			{
				throw new IllegalStateException("the world would not take " + id + " at " + x + " " + y + " " + z);
			}
		}

		@Override
		public void set(Cell cell, BlockState state)
		{
			BlockPos pos = new BlockPos(cell.x(), cell.y(), cell.z());
			this.world.setBlockState(pos, state, Block.NOTIFY_ALL);
			BlockState held = this.world.getBlockState(pos);
			if (held != state)
			{
				throw new IllegalStateException("the cell holds " + BlockArgumentParser.stringifyBlockState(held) + " after the set");
			}
		}
	}
}
