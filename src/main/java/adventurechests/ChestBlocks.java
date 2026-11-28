package adventurechests;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.PillarBlock;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

public final class ChestBlocks
{
	private static final String INSTANCE_DIMENSION_NAMESPACE = "fountain";
	private static final String INSTANCE_DIMENSION_PREFIX = "instance_";

	private static final Set<BlockState> STATES = Set.of(
			Blocks.OCHRE_FROGLIGHT.getDefaultState().with(PillarBlock.AXIS, Direction.Axis.X),
			Blocks.OCHRE_FROGLIGHT.getDefaultState().with(PillarBlock.AXIS, Direction.Axis.Z),
			Blocks.VERDANT_FROGLIGHT.getDefaultState().with(PillarBlock.AXIS, Direction.Axis.X),
			Blocks.PEARLESCENT_FROGLIGHT.getDefaultState().with(PillarBlock.AXIS, Direction.Axis.X),
			Blocks.PEARLESCENT_FROGLIGHT.getDefaultState().with(PillarBlock.AXIS, Direction.Axis.Z)
	);

	private ChestBlocks()
	{
	}

	public static boolean isChest(BlockState state)
	{
		return STATES.contains(state);
	}

	@Nullable
	public static String getInstanceId(World world)
	{
		Identifier dimension = world.getRegistryKey().getValue();
		if (!dimension.getNamespace().equals(INSTANCE_DIMENSION_NAMESPACE) || !dimension.getPath().startsWith(INSTANCE_DIMENSION_PREFIX))
		{
			return null;
		}

		String instanceId = dimension.getPath().substring(INSTANCE_DIMENSION_PREFIX.length());
		return instanceId.isEmpty() ? null : instanceId;
	}
}
