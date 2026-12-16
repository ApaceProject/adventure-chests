package adventurechests;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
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

        private void onBlockBroken(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity)
        {
                try
                {
                        if (!ChestBlocks.isChest(state))
                        {
                                return;
                        }

                        String instanceId = ChestBlocks.getInstanceId(level);
                        if (instanceId == null)
                        {
                                return;
                        }

                        String blockState = BlockStateParser.serialize(state);
                        String minecraftId = player.getGameProfile().id().toString();
                        String minecraftName = player.getGameProfile().name();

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
