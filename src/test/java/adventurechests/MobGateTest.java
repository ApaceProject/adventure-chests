package adventurechests;

import adventurechests.AdventureDefinition.Invalid;
import adventurechests.AdventureRulesTest.FakeWorld;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static adventurechests.AdventureDefinitionTest.CHEST;
import static adventurechests.AdventureDefinitionTest.STATES;
import static adventurechests.AdventureDefinitionTest.TEMPLATE;
import static adventurechests.AdventureDefinitionTest.definition;
import static adventurechests.AdventureDefinitionTest.refused;
import static adventurechests.AdventureRulesTest.CARRIER;
import static adventurechests.AdventureRulesTest.CHEST_CELL;
import static adventurechests.AdventureRulesTest.run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MobGateTest
{
	static final Set<String> WITHOUT_MOBS = Set.of("0e9742c4-be2b-4390-7854-c7c53a5c650c", "5bde1857-63b7-194d-8381-7e2bd2a15542", "edc99a3b-1c2f-9359-924e-e7c430553f36", "6a35308b-0b7a-55aa-b2ee-0d783c7728fc", "ff1200a8-2f3c-5d79-a922-e7c26a4e16d8", "4a5e7787-8105-55db-b30b-7451a44989da");

	static final String HIDDEN_CHEST = CHEST.substring(0, CHEST.length() - 1) + ", \"hidden\": \"minecraft:stone\"}";
	static final String GATED = definition(HIDDEN_CHEST, "[{\"id\": \"chest\", \"when\": {\"mobsCleared\": true}, \"then\": [{\"chest\": {}}]}]");

	static AdventureRules<String> gatedRules() throws Invalid
	{
		return new AdventureRules<>("i", AdventureDefinition.parse(GATED, TEMPLATE, STATES));
	}

	static FakeWorld world(int hostiles)
	{
		FakeWorld world = new FakeWorld();
		world.blocks.put(CHEST_CELL, CARRIER);
		world.hostiles = hostiles;
		return world;
	}

	@Test
	void theChestIsHiddenAtTheFirstSampleAndStaysHiddenWhileMobsLive() throws Invalid
	{
		AdventureRules<String> rules = gatedRules();
		FakeWorld world = world(3);

		run(rules, world, 1, 5);
		assertEquals(List.of(CHEST_CELL + " minecraft:stone"), world.sets);
		assertEquals("minecraft:stone", world.get(CHEST_CELL));

		run(rules, world, 6, 3000);
		assertEquals(List.of(CHEST_CELL + " minecraft:stone"), world.sets);
		assertFalse(rules.hasFired("chest"));
	}

	@Test
	void theChestAppearsOnceTheLastMobIsGoneAndTheClearHoldsForTwoSamples() throws Invalid
	{
		AdventureRules<String> rules = gatedRules();
		FakeWorld world = world(2);

		run(rules, world, 1, 200);
		world.hostiles = 1;
		run(rules, world, 201, 300);
		assertFalse(rules.hasFired("chest"));

		world.hostiles = 0;
		run(rules, world, 301, 305);
		assertFalse(rules.hasFired("chest"), "the first clear sample");
		assertEquals("minecraft:stone", world.get(CHEST_CELL));
		run(rules, world, 306, 310);
		assertTrue(rules.hasFired("chest"));
		assertEquals(CARRIER, world.get(CHEST_CELL));
	}

	@Test
	void aMobThatComesBackBeforeTheSecondSampleStartsTheCountAgain() throws Invalid
	{
		AdventureRules<String> rules = gatedRules();
		FakeWorld world = world(2);
		run(rules, world, 1, 200);

		world.hostiles = 0;
		run(rules, world, 201, 205);
		world.hostiles = 1;
		run(rules, world, 206, 210);
		world.hostiles = 0;
		run(rules, world, 211, 215);

		assertFalse(rules.hasFired("chest"));
		run(rules, world, 216, 220);
		assertTrue(rules.hasFired("chest"));
	}

	@Test
	void noPlayersMeansTheMobsAreUnknownAndNothingAppears() throws Invalid
	{
		AdventureRules<String> rules = gatedRules();
		FakeWorld world = world(-1);

		run(rules, world, 1, 5000);

		assertFalse(rules.hasFired("chest"));
		assertEquals("minecraft:stone", world.get(CHEST_CELL));
	}

	@Test
	void anAdventureWithoutAnyHostileMobIsOpenedAfterEnoughEmptySamples() throws Invalid
	{
		AdventureRules<String> rules = gatedRules();
		FakeWorld world = world(0);

		run(rules, world, 1, 1200);
		assertFalse(rules.hasFired("chest"));

		run(rules, world, 1201, 1310);
		assertTrue(rules.hasFired("chest"));
	}

	@Test
	void theRulesAreOffAndNothingChangesWhenTheChestIsNotAtItsCell() throws Invalid
	{
		AdventureRules<String> rules = gatedRules();
		FakeWorld world = world(2);
		world.blocks.remove(CHEST_CELL);

		run(rules, world, 1, 2000);

		assertTrue(rules.isOff());
		assertTrue(world.sets.isEmpty());
	}

	@Test
	void aFailedHideIsTriedAgainAndGivenUpAfterThree() throws Invalid
	{
		AdventureRules<String> rules = gatedRules();
		FakeWorld world = world(2);
		world.failing.put(CHEST_CELL, 2);

		run(rules, world, 1, 14);
		assertFalse(rules.isOff());
		assertEquals(CARRIER, world.get(CHEST_CELL));
		run(rules, world, 15, 15);
		assertEquals("minecraft:stone", world.get(CHEST_CELL));

		AdventureRules<String> giveUp = gatedRules();
		FakeWorld stuck = world(2);
		stuck.failing.put(CHEST_CELL, 5);
		run(giveUp, stuck, 1, 15);
		assertTrue(giveUp.isOff());
		assertEquals(CARRIER, stuck.get(CHEST_CELL));
	}

	@Test
	void aDefinitionWithoutAGatedRuleIsNeverCountedOrHidden() throws Invalid
	{
		AdventureRules<String> rules = AdventureRulesTest.panelRules();
		FakeWorld world = world(5);
		world.panel(true);

		run(rules, world, 1, 200);

		assertEquals(0, world.hostileCounts);
		assertEquals(List.of(CHEST_CELL + " " + CARRIER), world.sets, "the only set is the chest placed by the panel");
		assertTrue(rules.hasFired("chest"));
	}

	@Test
	void mobsClearedAndBlocksMustBothHold() throws Invalid
	{
		String when = "{\"mobsCleared\": true, \"blocks\": {\"cells\": [" + AdventureDefinitionTest.RED + "]}}";
		AdventureRules<String> rules = new AdventureRules<>("i", AdventureDefinition.parse(
				definition(HIDDEN_CHEST, "[{\"id\": \"chest\", \"when\": " + when + ", \"then\": [{\"chest\": {}}]}]"), TEMPLATE, STATES));
		FakeWorld world = world(1);
		run(rules, world, 1, 200);

		world.hostiles = 0;
		run(rules, world, 201, 400);
		assertFalse(rules.hasFired("chest"), "the panel is not done");

		world.blocks.put(AdventureRulesTest.RED_CELL, "minecraft:red_wool");
		run(rules, world, 401, 420);
		assertTrue(rules.hasFired("chest"));
	}

	@Test
	void mobsClearedNeedsAHiddenStateAndATrueOrFalse()
	{
		refused(definition(CHEST, "[{\"id\": \"chest\", \"when\": {\"mobsCleared\": true}, \"then\": [{\"chest\": {}}]}]"), "needs chest.cover");
		refused(definition(HIDDEN_CHEST, "[{\"id\": \"chest\", \"when\": {\"mobsCleared\": \"yes\"}, \"then\": []}]"), "when.mobsCleared is not true or");
		refused(definition(CHEST.substring(0, CHEST.length() - 1) + ", \"hidden\": \"minecraft:ochre_froglight[axis=x]\"}", "[]"), "is one of the chest blocks");
		refused(definition(CHEST.substring(0, CHEST.length() - 1) + ", \"hidden\": \"minecraft:nothing\"}", "[]"), "chest.hidden");
	}

	@Test
	void mobsClearedFalseIsRefused()
	{
		refused(definition(HIDDEN_CHEST, "[{\"id\": \"chest\", \"when\": {\"mobsCleared\": false}, \"then\": []}]"), "is false");
	}

	@Test
	void theRegionIsReadWithItsCornersInAnyOrder() throws Invalid
	{
		AdventureDefinition<String> definition = AdventureDefinition.parse(regionDefinition("[[5, 60, 3], [1, 50, -2]]"), TEMPLATE, STATES);
		AdventureDefinition.Region region = definition.rules.get(0).mobs().region();
		assertEquals(new AdventureDefinition.Cell(1, 50, -2), region.min());
		assertEquals(new AdventureDefinition.Cell(5, 60, 3), region.max());
		assertTrue(region.contains(new AdventureDefinition.Cell(5, 50, -2)));
		assertFalse(region.contains(new AdventureDefinition.Cell(6, 50, -2)));
		assertNull(AdventureDefinition.parse(GATED, TEMPLATE, STATES).rules.get(0).mobs().region());
	}

	@Test
	void everyChunkOfTheRegionIsPartOfTheLoadCheck() throws Invalid
	{
		AdventureDefinition<String> definition = AdventureDefinition.parse(regionDefinition("[[-6, 52, -6], [40, 58, 6]]"), TEMPLATE, STATES);
		List<AdventureDefinition.Cell> cells = definition.rules.get(0).cells();
		assertTrue(cells.contains(new AdventureDefinition.Cell(-6, 52, -6)));
		assertTrue(cells.contains(new AdventureDefinition.Cell(10, 52, -6)));
		assertTrue(cells.contains(new AdventureDefinition.Cell(26, 52, 6)));
		assertTrue(cells.contains(new AdventureDefinition.Cell(40, 52, 6)));

		AdventureRules<String> rules = new AdventureRules<>("i", definition);
		FakeWorld world = world(2);
		world.unloaded.add(List.of(40 >> 4, 6 >> 4));
		run(rules, world, 1, 2000);
		assertEquals(0, world.hostileCounts, "a chunk of the region is not loaded, so nothing is sampled");
	}

	@Test
	void aBadRegionIsRefused()
	{
		refused(regionDefinition("[[1, 50, 0]]"), "is not two cells");
		refused(regionDefinition("[[1, 50, 0], [2, 9999, 0]]"), "outside the world");
		refused(definition(HIDDEN_CHEST, "[{\"id\": \"chest\", \"when\": {\"mobsCleared\": {\"within\": [[0,50,0],[1,51,1]], \"x\": 1}}, \"then\": []}]"), "is not a field of mobsCleared");
	}

	static String regionDefinition(String within)
	{
		return definition(HIDDEN_CHEST, "[{\"id\": \"chest\", \"when\": {\"mobsCleared\": {\"within\": " + within + "}}, \"then\": [{\"chest\": {}}]}]");
	}

	private static AdventureDefinition.Mob mob(int id, int x, int y, int z)
	{
		return new AdventureDefinition.Mob(id, new AdventureDefinition.Cell(x, y, z));
	}

	@Test
	void onlyTheMobsInTheRegionCountAndOnesOutsideAreIgnored() throws Invalid
	{
		AdventureRules<String> rules = new AdventureRules<>("i", AdventureDefinition.parse(regionDefinition("[[0, 50, 0], [10, 60, 10]]"), TEMPLATE, STATES));
		FakeWorld world = world(0);
		world.mobs = List.of(mob(1, 2, 55, 2), mob(2, 3, 55, 3), mob(3, -20, 55, 0));
		run(rules, world, 1, 200);
		assertFalse(rules.hasFired("chest"));

		world.mobs = List.of(mob(3, -20, 55, 0));
		run(rules, world, 201, 215);
		assertTrue(rules.hasFired("chest"), "the mob outside the region never counted");
	}

	@Test
	void aMemberThatWalksOutStillCountsAndAnOutsiderWalkingInDoesNot() throws Invalid
	{
		AdventureRules<String> rules = new AdventureRules<>("i", AdventureDefinition.parse(regionDefinition("[[0, 50, 0], [10, 60, 10]]"), TEMPLATE, STATES));
		FakeWorld world = world(0);
		world.mobs = List.of(mob(1, 2, 55, 2), mob(3, -20, 55, 0));
		run(rules, world, 1, 200);

		world.mobs = List.of(mob(1, 40, 55, 2), mob(3, 5, 55, 5));
		run(rules, world, 201, 400);
		assertFalse(rules.hasFired("chest"), "the member outside the region is alive");

		world.mobs = List.of(mob(3, 5, 55, 5));
		run(rules, world, 401, 415);
		assertTrue(rules.hasFired("chest"), "the outsider inside the region is no member");
	}

	@Test
	void anUnknownMobCountIsNeitherClearNorSeen() throws Invalid
	{
		AdventureRules<String> rules = new AdventureRules<>("i", AdventureDefinition.parse(regionDefinition("[[0, 50, 0], [10, 60, 10]]"), TEMPLATE, STATES));
		FakeWorld world = world(-1);
		run(rules, world, 1, 5000);
		assertFalse(rules.hasFired("chest"));
	}

	@Test
	void theMobsAreReadOncePerSampleHoweverManyRulesWaitForThem() throws Invalid
	{
		String rule = "{\"id\": \"%s\", \"when\": {\"mobsCleared\": true}, \"then\": []}";
		String two = "[" + rule.formatted("a") + ", " + rule.formatted("b") + "]";
		AdventureRules<String> rules = new AdventureRules<>("i", AdventureDefinition.parse(definition(HIDDEN_CHEST, two), TEMPLATE, STATES));
		FakeWorld world = world(2);
		run(rules, world, 1, 200);
		assertEquals(20, world.hostileCounts, "samples at ticks 105 to 200, one read each");
	}

	@Test
	void everyDefinitionThatComesWithTheModIsReadable() throws IOException, URISyntaxException, Invalid
	{
		assertNotNull(MobGateTest.class.getResource("/adventure_chests/definitions/"));
		Path folder = Path.of(MobGateTest.class.getResource("/adventure_chests/definitions/").toURI());
		int count = 0;
		try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.json"))
		{
			for (Path file : files)
			{
				String id = file.getFileName().toString().replace(".json", "");
				assertEquals(id, UUID.fromString(id).toString());
				AdventureDefinition<String> definition = AdventureDefinition.parse(Files.readString(file), id, STATES);
				assertTrue(definition.hidesChest(), id);
				assertFalse(definition.rules.isEmpty(), id);
				if (id.equals(TutorialStepsTest.TUTORIAL))
				{
					count++;
					continue;
				}
				assertEquals(1, definition.rules.size(), id);
				assertTrue(definition.rules.get(0).mobsCleared() || WITHOUT_MOBS.contains(id), id);
				assertFalse(definition.rules.get(0).then().isEmpty(), id);
				assertTrue(STATES.inWorld(definition.chest.pos()), id);
				count++;
			}
		}
		assertEquals(27, count);
	}
}
