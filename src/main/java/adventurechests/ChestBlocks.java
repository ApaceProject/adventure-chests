package adventurechests;

import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

public final class ChestBlocks
{
        private static final String INSTANCE_DIMENSION_NAMESPACE = "fountain";
        private static final String INSTANCE_DIMENSION_PREFIX = "instance_";

        private static final Set<BlockState> STATES = Set.of(
                        Blocks.OCHRE_FROGLIGHT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
                        Blocks.OCHRE_FROGLIGHT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z),
                        Blocks.VERDANT_FROGLIGHT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
                        Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
                        Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z)
        );

        private ChestBlocks()
        {
        }

        public static boolean isChest(BlockState state)
        {
                return STATES.contains(state);
        }

        @Nullable
        public static String getInstanceId(Level level)
        {
                Identifier dimension = level.dimension().identifier();
                if (!dimension.getNamespace().equals(INSTANCE_DIMENSION_NAMESPACE) || !dimension.getPath().startsWith(INSTANCE_DIMENSION_PREFIX))
                {
                        return null;
                }

                String instanceId = dimension.getPath().substring(INSTANCE_DIMENSION_PREFIX.length());
                return instanceId.isEmpty() ? null : instanceId;
        }
}
