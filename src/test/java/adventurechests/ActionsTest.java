package adventurechests;

import adventurechests.AdventureDefinition.Cell;
import adventurechests.AdventureDefinition.Invalid;
import adventurechests.AdventureRulesTest.FakeWorld;
import org.junit.jupiter.api.Test;

import java.util.List;

import static adventurechests.AdventureDefinitionTest.CHEST;
import static adventurechests.AdventureDefinitionTest.STATES;
import static adventurechests.AdventureDefinitionTest.TEMPLATE;
import static adventurechests.AdventureDefinitionTest.refused;
import static adventurechests.AdventureRulesTest.CARRIER;
import static adventurechests.AdventureRulesTest.CHEST_CELL;
import static adventurechests.AdventureRulesTest.run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionsTest
{
	static final String COVERED = CHEST.substring(0, CHEST.length() - 1) + ", \"cover\": \"minecraft:stone\"}";
	static final Cell LOG = new Cell(5, 60, 5);
	static final Cell LEVER = new Cell(6, 53, 2);

	static String definition(String chest, String start, String rules)
	{
		return "{\"format\": 1, \"template\": \"" + TEMPLATE + "\", \"name\": \"Test\", \"chest\": " + chest + ", \"start\": " + start + ", \"rules\": " + rules + "}";
	}

	static AdventureRules<String> rules(String json) throws Invalid
	{
		return new AdventureRules<>("i", AdventureDefinition.parse(json, TEMPLATE, STATES));
	}

	static String rule(String when, String then)
	{
		return "[{\"id\": \"chest\", \"when\": " + when + ", \"then\": " + then + "}]";
	}

	static FakeWorld world()
	{
		FakeWorld world = new FakeWorld();
		world.blocks.put(CHEST_CELL, CARRIER);
		return world;
	}

	@Test
	void coverIsTheNewNameOfHiddenAndBothAreNotAllowed() throws Invalid
	{
		assertEquals("minecraft:stone", AdventureDefinition.parse(definition(COVERED, "[]", "[]"), TEMPLATE, STATES).chest.cover());
		assertEquals("minecraft:stone", AdventureDefinition.parse(definition(MobGateTest.HIDDEN_CHEST, "[]", "[]"), TEMPLATE, STATES).chest.cover());
		refused(definition(COVERED.substring(0, COVERED.length() - 1) + ", \"hidden\": \"minecraft:dirt\"}", "[]", "[]"), "both cover and hidden");
	}

	@Test
	void theStartStepsRunOnceBeforeTheRulesAndTheChestIsCoveredFirst() throws Invalid
	{
		String start = "[{\"setBlocks\": {\"cells\": [{\"pos\": [5, 60, 5], \"block\": \"minecraft:oak_sapling[stage=0]\"}, {\"pos\": [5, 61, 5], \"block\": \"minecraft:air\"}]}}]";
		AdventureRules<String> rules = rules(definition(COVERED, start, rule("{\"blocks\": {\"cells\": [{\"pos\": [5, 60, 5], \"is\": \"minecraft:oak_log\"}]}}", "[{\"chest\": {}}]")));
		FakeWorld world = world();
		world.blocks.put(LOG, "minecraft:oak_log[axis=y]");
		world.blocks.put(new Cell(5, 61, 5), "minecraft:oak_log[axis=y]");

		run(rules, world, 1, 5);
		assertEquals(List.of(CHEST_CELL + " minecraft:stone", LOG + " minecraft:oak_sapling[stage=0]", "5 61 5 minecraft:air"), world.sets);

		run(rules, world, 6, 3000);
		assertEquals(3, world.sets.size(), "nothing runs again while the sapling stays a sapling");
		assertFalse(rules.hasFired("chest"));

		world.blocks.put(LOG, "minecraft:oak_log[axis=y]");
		run(rules, world, 3001, 3020);
		assertTrue(rules.hasFired("chest"));
		assertEquals(CARRIER, world.get(CHEST_CELL));
	}

	@Test
	void theStartWaitsForItsChunksAndRetriesAFailedStepWithoutRepeatingTheDoneOnes() throws Invalid
	{
		String start = "[{\"setBlocks\": {\"cells\": [{\"pos\": [5, 60, 5], \"block\": \"minecraft:dirt\"}]}}, {\"summon\": {\"entity\": \"minecraft:skeleton\", \"pos\": [5.5, 60, 5.5]}}]";
		AdventureRules<String> rules = rules(definition(COVERED, start, "[]"));
		FakeWorld world = world();
		world.unloaded.add(List.of(5 >> 4, 5 >> 4));

		run(rules, world, 1, 50);
		assertTrue(world.sets.isEmpty());

		world.unloaded.clear();
		world.failures = 0;
		world.failing.put(LOG, 1);
		run(rules, world, 51, 80);
		assertEquals(List.of(CHEST_CELL + " minecraft:stone", LOG + " minecraft:dirt"), world.sets);
		assertEquals(List.of("minecraft:skeleton 5.5 60.0 5.5"), world.summoned);
		assertFalse(rules.isOff());
	}

	@Test
	void aStartThatKeepsFailingSwitchesTheRulesOff() throws Invalid
	{
		String start = "[{\"summon\": {\"entity\": \"minecraft:zombie\", \"pos\": [1, 60, 1]}}]";
		AdventureRules<String> rules = rules(definition(COVERED, start, "[]"));
		FakeWorld world = world();
		world.failures = 5;
		run(rules, world, 1, 100);
		assertTrue(rules.isOff());
	}

	@Test
	void setBlocksAndSummonRunAfterTheChestWhenTheRuleFiresAndOnlyOnce() throws Invalid
	{
		String then = "[{\"setBlocks\": {\"cells\": [{\"pos\": [0, 59, -3], \"block\": \"minecraft:air\"}, {\"pos\": [1, 59, -3], \"block\": \"minecraft:air\"}]}}, {\"chest\": {}}, {\"summon\": {\"entity\": \"minecraft:skeleton\", \"pos\": [2.5, 53, -4.5]}}]";
		AdventureRules<String> rules = rules(definition(COVERED, "[]", rule("{\"blocks\": {\"cells\": [{\"pos\": [6, 53, 2], \"is\": \"minecraft:lever[powered=true]\"}], \"latch\": true}}", then)));
		FakeWorld world = world();
		world.blocks.put(LEVER, "minecraft:lever[face=wall,facing=east,powered=false]");
		world.blocks.put(new Cell(0, 59, -3), "minecraft:stone");

		run(rules, world, 1, 300);
		assertTrue(world.summoned.isEmpty());

		world.blocks.put(LEVER, "minecraft:lever[face=wall,facing=east,powered=true]");
		run(rules, world, 301, 400);
		assertEquals(List.of("minecraft:skeleton 2.5 53.0 -4.5"), world.summoned);
		assertEquals("minecraft:air", world.get(new Cell(0, 59, -3)));
		assertEquals(CARRIER, world.get(CHEST_CELL));

		run(rules, world, 401, 1000);
		assertEquals(1, world.summoned.size());
	}

	@Test
	void aSoundIsPlayedAtItsPositionWhenTheRuleFiresAndOnlyOnce() throws Invalid
	{
		String then = "[{\"sound\": {\"sound\": \"minecraft:block.piston.extend\", \"pos\": [-9.5, 54, -1], \"volume\": 2}}, {\"chest\": {}}]";
		AdventureRules<String> rules = rules(definition(COVERED, "[]", rule("{\"blocks\": {\"cells\": [{\"pos\": [6, 53, 2], \"is\": \"minecraft:lever[powered=true]\"}], \"latch\": true}}", then)));
		FakeWorld world = world();
		world.blocks.put(LEVER, "minecraft:lever[face=wall,facing=east,powered=false]");
		run(rules, world, 1, 300);
		assertTrue(world.sounds.isEmpty());

		world.blocks.put(LEVER, "minecraft:lever[face=wall,facing=east,powered=true]");
		run(rules, world, 301, 400);
		assertEquals(List.of("minecraft:block.piston.extend -9.5 54.0 -1.0 2.0 1.0"), world.sounds);
		run(rules, world, 401, 1000);
		assertEquals(1, world.sounds.size());
	}

	@Test
	void aBadSoundIsRefusedWhenTheFileIsRead()
	{
		String chest = COVERED;
		refused(definition(chest, "[{\"sound\": {\"sound\": \"minecraft:nothing\", \"pos\": [1, 60, 1]}}]", "[]"), "Unknown sound event");
		refused(definition(chest, "[{\"sound\": {\"sound\": \"minecraft:block.piston.extend\", \"pos\": [1, 60]}}]", "[]"), "is not a position");
		refused(definition(chest, "[{\"sound\": {\"sound\": \"minecraft:block.piston.extend\", \"pos\": [1, 60, 1], \"volume\": 0}}]", "[]"), "is not above 0");
		refused(definition(chest, "[{\"sound\": {\"sound\": \"minecraft:block.piston.extend\", \"pos\": [1, 60, 1], \"pitch\": 3}}]", "[]"), "is not 0.5 to 2");
		refused(definition(chest, "[{\"sound\": {\"sound\": \"minecraft:block.piston.extend\", \"pos\": [1, 60, 1], \"loop\": true}}]", "[]"), "is not a field of sound");
	}

	@Test
	void aBlockRuleMatchesOnlyThePropertiesItNames() throws Invalid
	{
		String when = "{\"blocks\": {\"cells\": [{\"pos\": [6, 53, 2], \"is\": \"minecraft:lever[powered=true]\"}]}}";
		AdventureRules<String> rules = rules(definition(COVERED, "[]", rule(when, "[{\"chest\": {}}]")));
		FakeWorld world = world();
		world.blocks.put(LEVER, "minecraft:lever[face=ceiling,facing=north,powered=false]");
		run(rules, world, 1, 300);
		assertFalse(rules.hasFired("chest"));

		world.blocks.put(LEVER, "minecraft:lever[face=ceiling,facing=west,powered=true]");
		run(rules, world, 301, 320);
		assertTrue(rules.hasFired("chest"), "face and facing are not part of the test");

		refused(definition(COVERED, "[]", rule("{\"blocks\": {\"cells\": [{\"pos\": [6, 53, 2], \"is\": \"minecraft:lever[powered=maybe]\"}]}}", "[]")), "does not have powered=maybe");
	}

	@Test
	void theNewActionsAreCheckedWhenTheFileIsRead()
	{
		String chest = COVERED;
		refused(definition(chest, "[{\"chest\": {}}]", "[]"), "chest is not an action of start");
		refused(definition(chest, "[{\"setBlocks\": {\"cells\": []}}]", "[]"), "has no cells");
		refused(definition(chest, "[{\"setBlocks\": {\"cells\": [{\"pos\": [1, 60, 1], \"block\": \"minecraft:ochre_froglight[axis=x]\"}]}}]", "[]"), "is one of the chest blocks");
		refused(definition(chest, "[{\"setBlocks\": {\"cells\": [{\"pos\": [1, 60, 1], \"block\": \"minecraft:nothing\"}]}}]", "[]"), "Unknown block");
		refused(definition(chest, "[{\"setBlocks\": {\"cells\": [{\"pos\": [1, 9999, 1], \"block\": \"minecraft:air\"}]}}]", "[]"), "outside the world");
		refused(definition(chest, "[{\"summon\": {\"entity\": \"minecraft:nothing\", \"pos\": [1, 60, 1]}}]", "[]"), "Unknown entity");
		refused(definition(chest, "[{\"summon\": {\"entity\": \"minecraft:zombie\", \"pos\": [1, 60]}}]", "[]"), "is not a position");
		refused(definition(chest, "[{\"summon\": {\"entity\": \"minecraft:zombie\", \"pos\": [1, 60, 1], \"count\": 2}}]", "[]"), "is not a field of summon");
		refused(definition(chest, "[{\"teleport\": {}}]", "[]"), "is not an action this version knows");
	}
}
