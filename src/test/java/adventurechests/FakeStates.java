package adventurechests;

import adventurechests.AdventureDefinition.Cell;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class FakeStates implements AdventureDefinition.Resolver<String>
{
        private static final Map<String, Map<String, Set<String>>> BLOCKS = Map.ofEntries(
                        Map.entry("minecraft:air", Map.of()),
                        Map.entry("minecraft:stone", Map.of()),
                        Map.entry("minecraft:cobblestone", Map.of()),
                        Map.entry("minecraft:coal_ore", Map.of()),
                        Map.entry("minecraft:dirt", Map.of()),
                        Map.entry("minecraft:sandstone", Map.of()),
                        Map.entry("minecraft:water", Map.of()),
                        Map.entry("minecraft:red_wool", Map.of()),
                        Map.entry("minecraft:orange_wool", Map.of()),
                        Map.entry("minecraft:oak_sapling", Map.of("stage", Set.of("0", "1"))),
                        Map.entry("minecraft:oak_log", Map.of("axis", Set.of("x", "y", "z"))),
                        Map.entry("minecraft:lever", Map.of("face", Set.of("floor", "wall", "ceiling"), "facing", Set.of("north", "south", "east", "west"), "powered", Set.of("true", "false"))),
                        Map.entry("minecraft:ochre_froglight", Map.of("axis", Set.of("x", "y", "z"))),
                        Map.entry("minecraft:verdant_froglight", Map.of("axis", Set.of("x", "y", "z"))),
                        Map.entry("minecraft:pearlescent_froglight", Map.of("axis", Set.of("x", "y", "z")))
        );
        private static final Set<String> SOUNDS = Set.of("minecraft:block.piston.extend", "minecraft:block.lever.click");
        private static final Set<String> ENTITIES = Set.of("minecraft:skeleton", "minecraft:zombie", "minecraft:husk", "minecraft:creeper");
        private static final Set<String> CHESTS = Set.of("minecraft:ochre_froglight[axis=x]", "minecraft:ochre_froglight[axis=z]", "minecraft:verdant_froglight[axis=x]", "minecraft:pearlescent_froglight[axis=x]", "minecraft:pearlescent_froglight[axis=z]");

        @Override
        public Predicate<String> test(String state)
        {
                Map<String, String> wanted = properties(state);
                String block = block(state);
                return held -> block(held).equals(block) && properties(held).entrySet().containsAll(wanted.entrySet());
        }

        @Override
        public String carrier(String state)
        {
                properties(state);
                if (!CHESTS.contains(state))
                {
                        throw new IllegalArgumentException(state + " is not one of the chest blocks");
                }
                return state;
        }

        @Override
        public String plain(String state)
        {
                properties(state);
                if (CHESTS.contains(state))
                {
                        throw new IllegalArgumentException(state + " is one of the chest blocks");
                }
                return state;
        }

        @Override
        public void sound(String id)
        {
                if (!SOUNDS.contains(id))
                {
                        throw new IllegalArgumentException("Unknown sound event '" + id + "'");
                }
        }

        @Override
        public void entity(String id)
        {
                if (!ENTITIES.contains(id))
                {
                        throw new IllegalArgumentException("Unknown entity type '" + id + "'");
                }
        }

        @Override
        public boolean inWorld(Cell cell)
        {
                return cell.y() >= -64 && cell.y() < 320;
        }

        private static String block(String state)
        {
                int bracket = state.indexOf('[');
                return bracket < 0 ? state : state.substring(0, bracket);
        }

        private static Map<String, String> properties(String state)
        {
                String block = block(state);
                Map<String, Set<String>> known = BLOCKS.get(block);
                if (known == null)
                {
                        throw new IllegalArgumentException("Unknown block type '" + block + "'");
                }
                Map<String, String> properties = new LinkedHashMap<>();
                if (block.length() == state.length())
                {
                        return properties;
                }
                if (!state.endsWith("]"))
                {
                        throw new IllegalArgumentException("Unclosed properties in " + state);
                }
                for (String pair : state.substring(block.length() + 1, state.length() - 1).split(","))
                {
                        String[] parts = pair.split("=", 2);
                        if (parts.length != 2 || !known.containsKey(parts[0]) || !known.get(parts[0]).contains(parts[1]))
                        {
                                throw new IllegalArgumentException("Block " + block + " does not have " + pair);
                        }
                        properties.put(parts[0], parts[1]);
                }
                return properties;
        }
}
