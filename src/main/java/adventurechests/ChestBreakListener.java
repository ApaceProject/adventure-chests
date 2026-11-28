package adventurechests;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

final class ChestBreakListener
{
	static final String EVENT_TYPE = "adventureChestBroken";

	private final EventBusPublisher publisher;

	private ChestBreakListener(EventBusPublisher publisher)
	{
		this.publisher = publisher;
	}

	static void register(EventBusPublisher publisher)
	{
		ChestBreakListener listener = new ChestBreakListener(publisher);
		PlayerBlockBreakEvents.AFTER.register(listener::onBlockBroken);
	}

	private void onBlockBroken(World world, PlayerEntity player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity)
	{
		try
		{
			if (!ChestBlocks.isChest(state))
			{
				return;
			}

			String instanceId = ChestBlocks.getInstanceId(world);
			if (instanceId == null)
			{
				return;
			}

			String blockState = BlockArgumentParser.stringifyBlockState(state);
			String minecraftId = player.getGameProfile().getId().toString();
			String minecraftName = player.getGameProfile().getName();

			AdventureChests.LOGGER.info("Chest block broken in instance {} at {} {} {}: {} by {} ({})", instanceId, pos.getX(), pos.getY(), pos.getZ(), blockState, minecraftName, minecraftId);

			this.publisher.publish("buildplate_" + instanceId, EVENT_TYPE, toJson(minecraftId, minecraftName, blockState, pos.getX(), pos.getY(), pos.getZ()));
		}
		catch (Throwable throwable)
		{
			try
			{
				AdventureChests.LOGGER.warn("Could not report a broken adventure chest", throwable);
			}
			catch (Throwable ignored)
			{
			}
		}
	}

	static String toJson(String minecraftId, String minecraftName, String blockState, int x, int y, int z)
	{
		StringBuilder builder = new StringBuilder();
		builder.append("{\"minecraftId\":");
		appendString(builder, minecraftId);
		builder.append(",\"minecraftName\":");
		appendString(builder, minecraftName);
		builder.append(",\"blockState\":");
		appendString(builder, blockState);
		builder.append(",\"x\":").append(x);
		builder.append(",\"y\":").append(y);
		builder.append(",\"z\":").append(z);
		builder.append('}');
		return builder.toString();
	}

	private static void appendString(StringBuilder builder, String value)
	{
		builder.append('"');
		for (int index = 0; index < value.length(); index++)
		{
			char character = value.charAt(index);
			if (character == '"' || character == '\\')
			{
				builder.append('\\').append(character);
			}
			else if (character < 32 || character >= 127)
			{
				builder.append(String.format(Locale.ROOT, "\\u%04x", (int) character));
			}
			else
			{
				builder.append(character);
			}
		}
		builder.append('"');
	}
}
