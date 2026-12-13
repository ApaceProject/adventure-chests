package adventurechests;

import adventurechests.AdventureDefinition.Action;
import adventurechests.AdventureDefinition.Cell;
import adventurechests.AdventureDefinition.Chest;
import adventurechests.AdventureDefinition.Invalid;
import adventurechests.AdventureDefinition.PlaceChest;
import adventurechests.AdventureDefinition.Rule;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static adventurechests.AdventureDefinitionTest.CHEST;
import static adventurechests.AdventureDefinitionTest.ORANGE;
import static adventurechests.AdventureDefinitionTest.RED;
import static adventurechests.AdventureDefinitionTest.blocks;
import static adventurechests.AdventureDefinitionTest.definition;
import static adventurechests.AdventureDefinitionTest.parse;
import static adventurechests.AdventureDefinitionTest.rules;
import static adventurechests.AdventureDefinitionTest.withRule;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdventureRulesTest
{
        static final Cell CHEST_CELL = new Cell(-3, 51, -1);
        static final Cell RED_CELL = new Cell(-2, 49, 0);
        static final Cell ORANGE_CELL = new Cell(-1, 49, 0);
        static final String CARRIER = "minecraft:ochre_froglight[axis=z]";

        static final class FakeWorld implements AdventureRules.World<String>
        {
                final Map<Cell, String> blocks = new HashMap<>();
                final Set<List<Integer>> unloaded = new HashSet<>();
                final Map<Cell, Integer> failing = new HashMap<>();
                final List<String> sets = new ArrayList<>();
                final List<String> summoned = new ArrayList<>();
                final List<String> sounds = new ArrayList<>();
                final List<String> messages = new ArrayList<>();
                final Set<Cell> mined = new HashSet<>();
                final Set<Cell> placed = new HashSet<>();
                final Set<Cell> used = new HashSet<>();
                final Set<String> killed = new HashSet<>();
                boolean playersPresent = false;
                int failures = 0;
                int meals = 0;
                int hostiles = 0;
                int hostileCounts = 0;
                List<AdventureDefinition.Mob> mobs = null;

                @Override
                public int eaten()
                {
                        return this.meals;
                }

                @Override
                public boolean isLoaded(Cell cell)
                {
                        return !this.unloaded.contains(List.of(cell.x() >> 4, cell.z() >> 4));
                }

                @Override
                public String get(Cell cell)
                {
                        return this.blocks.getOrDefault(cell, "minecraft:air");
                }

                @Override
                public void set(Cell cell, String state)
                {
                        int failing = this.failing.getOrDefault(cell, 0);
                        if (this.failures > 0 || failing > 0)
                        {
                                this.failures = Math.max(0, this.failures - 1);
                                this.failing.put(cell, Math.max(0, failing - 1));
                                throw new IllegalStateException("the world would not take " + state + " at " + cell);
                        }
                        this.blocks.put(cell, state);
                        this.sets.add(cell + " " + state);
                }

                @Override
                public boolean isChest(String state)
                {
                        return state.startsWith("minecraft:ochre_froglight") || state.startsWith("minecraft:verdant_froglight") || state.startsWith("minecraft:pearlescent_froglight");
                }

                @Override
                public void playSound(String sound, double x, double y, double z, float volume, float pitch)
                {
                        this.sounds.add(sound + " " + x + " " + y + " " + z + " " + volume + " " + pitch);
                }

                @Override
                public void playSoundToAll(String sound, float volume, float pitch)
                {
                        this.sounds.add(sound + " all " + volume + " " + pitch);
                }

                @Override
                public void message(String text)
                {
                        this.messages.add(text);
                }

                @Override
                public boolean playerPresent()
                {
                        return this.playersPresent;
                }

                @Override
                public boolean wasMined(Cell cell)
                {
                        return this.mined.contains(cell);
                }

                @Override
                public boolean wasPlaced(Cell cell)
                {
                        return this.placed.contains(cell);
                }

                @Override
                public boolean wasUsed(Cell cell)
                {
                        return this.used.contains(cell);
                }

                @Override
                public boolean wasKilled(String mobId)
                {
                        return this.killed.contains(mobId);
                }

                @Override
                public void summon(String entity, double x, double y, double z)
                {
                        if (this.failures > 0)
                        {
                                this.failures--;
                                throw new IllegalStateException("the world would not take " + entity);
                        }
                        this.summoned.add(entity + " " + x + " " + y + " " + z);
                }

                @Override
                public Optional<List<AdventureDefinition.Mob>> hostiles()
                {
                        this.hostileCounts++;
                        if (this.mobs != null)
                        {
                                return Optional.of(this.mobs);
                        }
                        if (this.hostiles < 0)
                        {
                                return Optional.empty();
                        }
                        List<AdventureDefinition.Mob> list = new ArrayList<>();
                        for (int index = 0; index < this.hostiles; index++)
                        {
                                list.add(new AdventureDefinition.Mob(index, new Cell(0, 0, 0)));
                        }
                        return Optional.of(list);
                }

                void panel(boolean done)
                {
                        this.blocks.put(RED_CELL, done ? "minecraft:red_wool" : "minecraft:air");
                        this.blocks.put(ORANGE_CELL, done ? "minecraft:orange_wool" : "minecraft:air");
                }
        }

        static AdventureRules<String> panelRules() throws Invalid
        {
                return new AdventureRules<>("i", parse(withRule(blocks(RED, ORANGE))));
        }

        static void run(AdventureRules<String> rules, FakeWorld world, long from, long to)
        {
                for (long tick = from; tick <= to; tick++)
                {
                        rules.tick(tick, world);
                }
        }

        @Test
        void anIdleWorldFiresNothing() throws Invalid
        {
                AdventureRules<String> rules = panelRules();
                FakeWorld world = new FakeWorld();
                world.blocks.put(RED_CELL, "minecraft:red_wool");

                run(rules, world, 1, 3000);

                assertTrue(world.sets.isEmpty());
                assertFalse(rules.hasFired("chest"));
        }

        @Test
        void samplingStartsAHundredTicksAfterTheChunksAreLoadedAndNeedsTwoTrueSamples() throws Invalid
        {
                AdventureRules<String> rules = panelRules();
                FakeWorld world = new FakeWorld();
                world.panel(true);

                run(rules, world, 1, 109);
                assertTrue(world.sets.isEmpty(), "loaded at tick 5, first sample at 105, second at 110");

                run(rules, world, 110, 110);
                assertEquals(List.of(CHEST_CELL + " " + CARRIER), world.sets);
                assertTrue(rules.hasFired("chest"));
        }

        @Test
        void theTwoTrueSamplesMustFollowEachOther() throws Invalid
        {
                AdventureRules<String> rules = panelRules();
                FakeWorld world = new FakeWorld();

                run(rules, world, 1, 104);
                world.panel(true);
                run(rules, world, 105, 109);
                world.panel(false);
                run(rules, world, 110, 114);
                world.panel(true);
                run(rules, world, 115, 119);
                assertTrue(world.sets.isEmpty(), "true at 105, false at 110, true at 115");

                run(rules, world, 120, 120);
                assertEquals(1, world.sets.size());
        }

        @Test
        void aRuleFiresOnce() throws Invalid
        {
                AdventureRules<String> rules = panelRules();
                FakeWorld world = new FakeWorld();
                world.panel(true);
                run(rules, world, 1, 110);
                world.blocks.put(CHEST_CELL, "minecraft:air");

                for (long tick = 111; tick < 1000; tick += 20)
                {
                        world.panel(tick % 40 < 20);
                        run(rules, world, tick, tick + 19);
                }

                assertEquals(1, world.sets.size());
                assertEquals("minecraft:air", world.get(CHEST_CELL));
        }

        @Test
        void aRuleWaitsForEveryChunkOfItsCellsAndThatIsNoFailure() throws Invalid
        {
                AdventureRules<String> rules = panelRules();
                FakeWorld world = new FakeWorld();
                world.panel(true);
                world.unloaded.add(List.of(-1, -1));

                run(rules, world, 1, 500);
                assertTrue(world.sets.isEmpty(), "the chest's chunk is not loaded");
                assertFalse(rules.isOff());

                world.unloaded.clear();
                run(rules, world, 501, 609);
                assertTrue(world.sets.isEmpty(), "loaded at 505, first sample at 605, second at 610");
                run(rules, world, 610, 610);
                assertEquals(1, world.sets.size());
        }

        @Test
        void anUnloadedChunkStartsTheHundredTicksAgain() throws Invalid
        {
                AdventureRules<String> rules = panelRules();
                FakeWorld world = new FakeWorld();
                world.panel(true);
                run(rules, world, 1, 105);
                world.unloaded.add(List.of(-1, 0));
                run(rules, world, 106, 199);
                world.unloaded.clear();

                run(rules, world, 200, 304);
                assertTrue(world.sets.isEmpty(), "loaded again at 200, first sample at 300, second at 305");
                run(rules, world, 305, 305);
                assertEquals(1, world.sets.size());
        }

        @Test
        void aFailedActionIsTriedAgainWithoutTestingTheConditionAgain() throws Invalid
        {
                AdventureRules<String> rules = panelRules();
                FakeWorld world = new FakeWorld();
                world.panel(true);
                world.failures = 1;

                run(rules, world, 1, 110);
                assertTrue(world.sets.isEmpty());
                assertFalse(rules.hasFired("chest"), "a rule is marked fired only after its last action has run");

                world.panel(false);
                run(rules, world, 111, 115);
                assertEquals(List.of(CHEST_CELL + " " + CARRIER), world.sets);
                assertTrue(rules.hasFired("chest"));
                assertFalse(rules.isOff());
        }

        @Test
        void aFailedActionWaitsForItsChunk() throws Invalid
        {
                AdventureRules<String> rules = panelRules();
                FakeWorld world = new FakeWorld();
                world.panel(true);
                world.failures = 2;
                run(rules, world, 1, 115);
                world.unloaded.add(List.of(-1, -1));

                run(rules, world, 116, 400);
                assertFalse(rules.isOff(), "two failures, then the rule waits for its chunk");
                assertTrue(world.sets.isEmpty());

                world.unloaded.clear();
                run(rules, world, 401, 405);
                assertEquals(1, world.sets.size());
                assertTrue(rules.hasFired("chest"));
        }

        @Test
        void threeFailuresOfOneActionSwitchTheInstanceOff() throws Invalid
        {
                AdventureRules<String> rules = new AdventureRules<>("i", parse(definition(CHEST,
                                "[{\"id\": \"chest\", \"when\": " + blocks(RED, ORANGE) + ", \"then\": [{\"chest\": {}}]},"
                                                + " {\"id\": \"other\", \"when\": {}, \"then\": []}]")));
                FakeWorld world = new FakeWorld();
                world.panel(true);
                world.failures = 3;

                run(rules, world, 1, 119);
                assertFalse(rules.isOff(), "failed at 110 and 115");
                run(rules, world, 120, 120);
                assertTrue(rules.isOff(), "the third failure at 120");

                world.failures = 0;
                run(rules, world, 121, 1000);
                assertTrue(world.sets.isEmpty());
                assertFalse(rules.hasFired("chest"));
                assertTrue(rules.hasFired("other"), "it fired at 105, before the instance was switched off");
        }

        @Test
        void theActionsBeforeAFailedOneAreNotRepeated() throws Invalid
        {
                Cell second = new Cell(5, 51, 5);
                AdventureDefinition<String> parsed = parse(withRule(blocks(RED, ORANGE)));
                List<Action<String>> then = List.of(new PlaceChest<>(parsed.chest), new PlaceChest<>(new Chest<>(second, CARRIER, null)));
                AdventureDefinition<String> definition = new AdventureDefinition<>(parsed.template, parsed.name, parsed.chest, List.of(),
                                List.of(new Rule<>("chest", parsed.rules.get(0).blocks(), null, then)));
                AdventureRules<String> rules = new AdventureRules<>("i", definition);
                FakeWorld world = new FakeWorld();
                world.panel(true);
                world.failing.put(second, 1);

                run(rules, world, 1, 110);
                assertEquals(List.of(CHEST_CELL + " " + CARRIER), world.sets);
                assertFalse(rules.hasFired("chest"));

                run(rules, world, 111, 200);
                assertEquals(List.of(CHEST_CELL + " " + CARRIER, second + " " + CARRIER), world.sets);
                assertTrue(rules.hasFired("chest"));
        }

        @Test
        void theFailuresOfOneActionDoNotCountAgainstTheNext() throws Invalid
        {
                Cell second = new Cell(5, 51, 5);
                AdventureDefinition<String> parsed = parse(withRule(blocks(RED, ORANGE)));
                List<Action<String>> then = List.of(new PlaceChest<>(parsed.chest), new PlaceChest<>(new Chest<>(second, CARRIER, null)));
                AdventureRules<String> rules = new AdventureRules<>("i", new AdventureDefinition<>(parsed.template, parsed.name, parsed.chest, List.of(),
                                List.of(new Rule<>("chest", parsed.rules.get(0).blocks(), null, then))));
                FakeWorld world = new FakeWorld();
                world.panel(true);
                world.failing.put(CHEST_CELL, 2);
                world.failing.put(second, 2);

                run(rules, world, 1, 129);
                assertFalse(rules.isOff(), "the first action failed at 110 and 115, the second at 120 and 125");
                assertFalse(rules.hasFired("chest"));

                run(rules, world, 130, 130);
                assertEquals(List.of(CHEST_CELL + " " + CARRIER, second + " " + CARRIER), world.sets);
                assertTrue(rules.hasFired("chest"));
        }

        @Test
        void theRulesAfterTheOneThatSwitchesTheInstanceOffDoNotRunInThatTick() throws Invalid
        {
                Cell stone = new Cell(0, 50, 0);
                Cell other = new Cell(5, 51, 5);
                AdventureDefinition<String> parsed = parse(definition(CHEST,
                                "[{\"id\": \"chest\", \"when\": " + blocks(RED, ORANGE) + ", \"then\": [{\"chest\": {}}]},"
                                                + " {\"id\": \"other\", \"when\": " + blocks("{\"pos\": [0, 50, 0], \"is\": \"minecraft:stone\"}") + ", \"then\": []}]"));
                Rule<String> second = new Rule<>("other", parsed.rules.get(1).blocks(), null, List.of(new PlaceChest<>(new Chest<>(other, CARRIER, null))));
                AdventureRules<String> rules = new AdventureRules<>("i", new AdventureDefinition<>(parsed.template, parsed.name, parsed.chest, List.of(),
                                List.of(parsed.rules.get(0), second)));
                FakeWorld world = new FakeWorld();
                world.panel(true);
                world.failing.put(CHEST_CELL, 3);

                run(rules, world, 1, 114);
                world.blocks.put(stone, "minecraft:stone");
                run(rules, world, 115, 1000);

                assertTrue(rules.isOff(), "the chest action failed at 110, 115 and 120");
                assertFalse(rules.hasFired("other"), "its second true sample was at 120, after the third failure");
                assertTrue(world.sets.isEmpty());
        }

        @Test
        void aLatchRemembersACellThatMatchedOnce() throws Invalid
        {
                AdventureRules<String> rules = new AdventureRules<>("i", parse(withRule("{\"blocks\": {\"cells\": [" + RED + ", " + ORANGE + "], \"latch\": true}}")));
                FakeWorld world = new FakeWorld();

                run(rules, world, 1, 104);
                world.blocks.put(RED_CELL, "minecraft:red_wool");
                run(rules, world, 105, 109);
                world.blocks.put(RED_CELL, "minecraft:air");
                run(rules, world, 110, 114);
                world.blocks.put(ORANGE_CELL, "minecraft:orange_wool");
                run(rules, world, 115, 115);

                assertEquals(1, world.sets.size(), "a latched rule fires on the first sample in which it holds");
        }

        @Test
        void aLatchRecordsNothingBeforeSamplingStarts() throws Invalid
        {
                AdventureRules<String> rules = new AdventureRules<>("i", parse(withRule("{\"blocks\": {\"cells\": [" + RED + ", " + ORANGE + "], \"latch\": true}}")));
                FakeWorld world = new FakeWorld();
                world.blocks.put(RED_CELL, "minecraft:red_wool");
                run(rules, world, 1, 54);
                world.blocks.put(RED_CELL, "minecraft:air");
                world.blocks.put(ORANGE_CELL, "minecraft:orange_wool");

                run(rules, world, 55, 400);
                assertTrue(world.sets.isEmpty());

                world.blocks.put(RED_CELL, "minecraft:red_wool");
                run(rules, world, 401, 405);
                assertEquals(1, world.sets.size());
        }

        @Test
        void minCountsAnyOfTheCells() throws Invalid
        {
                AdventureRules<String> rules = new AdventureRules<>("i", parse(withRule("{\"blocks\": {\"cells\": [" + RED + ", " + ORANGE + "], \"min\": 1}}")));
                FakeWorld world = new FakeWorld();
                world.blocks.put(ORANGE_CELL, "minecraft:orange_wool");

                run(rules, world, 1, 110);

                assertEquals(1, world.sets.size());
        }

        @Test
        void aNotCellHoldsWhileTheBlockIsGone() throws Invalid
        {
                AdventureRules<String> rules = new AdventureRules<>("i", parse(withRule(blocks("{\"pos\": [0, 50, 0], \"not\": \"minecraft:stone\"}"))));
                FakeWorld world = new FakeWorld();
                world.blocks.put(new Cell(0, 50, 0), "minecraft:stone");

                run(rules, world, 1, 300);
                assertTrue(world.sets.isEmpty());

                world.blocks.put(new Cell(0, 50, 0), "minecraft:air");
                run(rules, world, 301, 310);
                assertEquals(1, world.sets.size());
        }

        @Test
        void aRuleWithoutAConditionFiresAtTheFirstSample() throws Invalid
        {
                AdventureRules<String> rules = new AdventureRules<>("i", parse(definition(CHEST, rules("{}", "[{\"chest\": {}}]"))));
                FakeWorld world = new FakeWorld();

                run(rules, world, 1, 104);
                assertTrue(world.sets.isEmpty());
                run(rules, world, 105, 105);
                assertEquals(1, world.sets.size());
        }

        @Test
        void theChestReplacesWhateverTheCellHolds() throws Invalid
        {
                AdventureRules<String> rules = panelRules();
                FakeWorld world = new FakeWorld();
                world.panel(true);
                world.blocks.put(CHEST_CELL, "minecraft:stone");

                run(rules, world, 1, 110);

                assertEquals(CARRIER, world.get(CHEST_CELL));
        }
}
