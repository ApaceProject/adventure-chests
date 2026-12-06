package adventurechests;

import adventurechests.AdventureDefinition.Cell;
import adventurechests.AdventureDefinition.Invalid;
import adventurechests.AdventureRulesTest.FakeWorld;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static adventurechests.AdventureDefinitionTest.CHEST;
import static adventurechests.AdventureDefinitionTest.STATES;
import static adventurechests.AdventureDefinitionTest.TEMPLATE;
import static adventurechests.AdventureDefinitionTest.definition;
import static adventurechests.AdventureDefinitionTest.refused;
import static adventurechests.AdventureRulesTest.run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TutorialStepsTest
{
	static final String TUTORIAL = "42c2d6a1-23a0-5d0b-961f-2ae40335c84f";

	static final Cell COAL = new Cell(-1, 31, -1);
	static final Cell SECOND_COAL = new Cell(-1, 31, 0);
	static final Cell MARKER = new Cell(-5, 28, -5);
	static final Cell SKELETON_MARKER = new Cell(-5, 28, -4);
	static final Cell CHEST_CELL = new Cell(1, 35, 1);
	static final String VERDANT = "minecraft:verdant_froglight[axis=x]";

	static final String HIDDEN_CHEST = CHEST.substring(0, CHEST.length() - 1) + ", \"hidden\": \"minecraft:stone\"}";

	static AdventureDefinition<String> tutorial() throws IOException, Invalid
	{
		try (InputStream stream = TutorialStepsTest.class.getResourceAsStream("/adventure_chests/definitions/" + TUTORIAL + ".json"))
		{
			return AdventureDefinition.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8), TUTORIAL, STATES);
		}
	}

	static FakeWorld plate()
	{
		FakeWorld world = new FakeWorld();
		world.blocks.put(CHEST_CELL, VERDANT);
		for (Cell coal : List.of(COAL, new Cell(-1, 31, 0), new Cell(0, 31, -1), new Cell(0, 31, 0)))
		{
			world.blocks.put(coal, "minecraft:coal_ore");
		}
		world.blocks.put(MARKER, "minecraft:dirt");
		world.blocks.put(SKELETON_MARKER, "minecraft:dirt");
		world.mobs = List.of();
		return world;
	}

	@Test
	void theTutorialDefinitionListsTheRulesInTheOrderThatKeepsTheChestBehindTheZombie() throws IOException, Invalid
	{
		AdventureDefinition<String> definition = tutorial();

		assertEquals(List.of("skeleton", "chest", "zombie"), definition.rules.stream().map(rule -> rule.id()).toList());
		assertTrue(definition.hidesChest());
		assertTrue(definition.rules.get(2).eaten());
		assertFalse(definition.rules.get(0).eaten());
		assertTrue(definition.rules.get(1).mobsCleared());
	}

	@Test
	void theMealIsAConditionThatIsTrueOrLeftOut() throws Invalid
	{
		String then = "[{\"summon\": {\"entity\": \"minecraft:zombie\", \"pos\": [0, 50, 0]}}]";
		assertTrue(AdventureDefinition.parse(definition(HIDDEN_CHEST, "[{\"id\": \"zombie\", \"when\": {\"eaten\": true}, \"then\": " + then + "}]"), TEMPLATE, STATES).rules.get(0).eaten());
		refused(definition(HIDDEN_CHEST, "[{\"id\": \"zombie\", \"when\": {\"eaten\": false}, \"then\": " + then + "}]"), "when.eaten is false");
		refused(definition(HIDDEN_CHEST, "[{\"id\": \"zombie\", \"when\": {\"eaten\": 1}, \"then\": " + then + "}]"), "when.eaten is not true");
		refused(definition(HIDDEN_CHEST, "[{\"id\": \"zombie\", \"when\": {\"eaten\": \"yes\"}, \"then\": " + then + "}]"), "when.eaten is not true");
	}

	@Test
	void aMealAloneBringsNothingBeforeTheSkeletonHasCome() throws IOException, Invalid
	{
		AdventureRules<String> rules = new AdventureRules<>("i", tutorial());
		FakeWorld world = plate();

		run(rules, world, 1, 400);
		assertEquals(List.of(CHEST_CELL + " minecraft:air"), world.sets);
		assertTrue(world.summoned.isEmpty());

		world.meals = 1;
		run(rules, world, 401, 700);
		assertTrue(world.summoned.isEmpty(), "a meal before the coal does not bring the zombie");
		assertEquals("minecraft:dirt", world.get(MARKER));
		assertEquals("minecraft:air", world.get(CHEST_CELL));
	}

	@Test
	void theTutorialRunsFromCoalToSkeletonToMealToZombieToChest() throws IOException, Invalid
	{
		AdventureRules<String> rules = new AdventureRules<>("i", tutorial());
		FakeWorld world = plate();

		run(rules, world, 1, 300);
		assertTrue(world.summoned.isEmpty(), "nothing comes before the coal is mined");

		world.blocks.put(COAL, "minecraft:air");
		run(rules, world, 301, 310);
		assertTrue(world.summoned.isEmpty(), "one coal is not enough, so the hotbar line can be read");

		world.blocks.put(SECOND_COAL, "minecraft:air");
		run(rules, world, 311, 320);
		assertEquals(List.of("minecraft:skeleton -1.5 35.0 1.5"), world.summoned);
		world.mobs = List.of(new AdventureDefinition.Mob("skeleton", new Cell(-2, 35, 1)));

		run(rules, world, 321, 400);
		assertEquals("minecraft:air", world.get(CHEST_CELL), "the chest stays covered while the skeleton lives");

		world.mobs = List.of();
		run(rules, world, 401, 460);
		assertEquals("minecraft:air", world.get(CHEST_CELL), "the chest does not come between the skeleton and the zombie");
		assertEquals(1, world.summoned.size());

		world.meals = 1;
		run(rules, world, 461, 465);
		assertEquals(List.of("minecraft:skeleton -1.5 35.0 1.5", "minecraft:zombie 1.5 35.0 -1.5"), world.summoned);
		world.mobs = List.of(new AdventureDefinition.Mob("zombie", new Cell(1, 35, -2)));

		run(rules, world, 466, 600);
		assertEquals("minecraft:air", world.get(CHEST_CELL), "the chest stays covered while the zombie lives");

		world.mobs = List.of();
		run(rules, world, 601, 630);
		assertEquals(VERDANT, world.get(CHEST_CELL));
		assertTrue(rules.hasFired("chest"));
	}

	@Test
	void aMealBeforeTheCoalBringsTheSkeletonFirstAndThenTheZombieAndTheChestWaitsForBoth() throws IOException, Invalid
	{
		AdventureRules<String> rules = new AdventureRules<>("i", tutorial());
		FakeWorld world = plate();

		world.meals = 1;
		run(rules, world, 1, 200);
		assertTrue(world.summoned.isEmpty());

		world.blocks.put(COAL, "minecraft:air");
		world.blocks.put(SECOND_COAL, "minecraft:air");
		run(rules, world, 201, 205);
		assertEquals(List.of("minecraft:skeleton -1.5 35.0 1.5", "minecraft:zombie 1.5 35.0 -1.5"), world.summoned);
		assertEquals("minecraft:cobblestone", world.get(SKELETON_MARKER));
		world.mobs = List.of(new AdventureDefinition.Mob("zombie", new Cell(1, 35, -2)), new AdventureDefinition.Mob("skeleton", new Cell(-2, 35, 1)));
		run(rules, world, 206, 400);
		assertEquals("minecraft:air", world.get(CHEST_CELL));

		world.mobs = List.of();
		run(rules, world, 401, 440);
		assertEquals(VERDANT, world.get(CHEST_CELL));
	}
}
