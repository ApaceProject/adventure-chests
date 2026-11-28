package adventurechests;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstanceTemplatesTest
{
	static final String TEMPLATE = "5a9cf7fd-81aa-5c81-aeda-99d40ea9cd6b";
	static final long GRACE = InstanceTemplates.GRACE_TICKS;

	static String instance()
	{
		return UUID.randomUUID().toString();
	}

	static void started(String instanceId, String type)
	{
		InstanceTemplates.started("{\"instanceId\": \"" + instanceId + "\", \"playerId\": \"d1f1305ac173cf47\", \"encounterId\": \"" + instance()
				+ "\", \"buildplateId\": \"" + TEMPLATE + "\", \"address\": \"127.0.0.1\", \"port\": 25565, \"type\": \"" + type + "\"}");
	}

	static long warnings(LogLines log, String instanceId)
	{
		return log.about(instanceId).stream().filter(line -> line.equals("WARN No started event was seen for instance " + instanceId
				+ ", it gets no rules and its zombies and skeletons behave as in vanilla")).count();
	}

	static List<String> forgotten(LogLines log, String instanceId)
	{
		return log.about(instanceId).stream().filter(line -> line.contains("without a stopped event")).toList();
	}

	@Test
	void aStartedAdventureIsKnown()
	{
		try (LogLines log = new LogLines())
		{
			String encounter = instance();
			String adventure = instance();
			String buildplate = instance();
			started(encounter, "ENCOUNTER");
			started(adventure, "PLAYER_ADVENTURE");
			started(buildplate, "PLAY");

			assertTrue(InstanceTemplates.isAdventure(encounter));
			assertTrue(InstanceTemplates.isAdventure(adventure));
			assertFalse(InstanceTemplates.isAdventure(buildplate));
			assertEquals(TEMPLATE, InstanceTemplates.ticked(encounter, 500).templateId);
			assertNotNull(InstanceTemplates.ticked(buildplate, 500));
			assertEquals(List.of("INFO Instance " + encounter + " started as ENCOUNTER from template " + TEMPLATE), log.about(encounter));
			assertEquals(0, warnings(log, adventure) + warnings(log, buildplate));
		}
	}

	@Test
	void theTickCheckWarnsOnceWhenADimensionHasNoEntryAHundredTicksAfterItsFirstTick()
	{
		try (LogLines log = new LogLines())
		{
			String id = instance();
			for (long tick = 1; tick <= GRACE; tick++)
			{
				assertNull(InstanceTemplates.ticked(id, tick));
			}
			assertEquals(0, warnings(log, id), "nothing within the grace");

			assertNull(InstanceTemplates.ticked(id, GRACE + 1));
			assertEquals(1, warnings(log, id));

			for (long tick = GRACE + 2; tick < 1000; tick++)
			{
				InstanceTemplates.ticked(id, tick);
			}
			assertEquals(1, warnings(log, id), "once");
		}
	}

	@Test
	void aStartedThatArrivesWithinTheGraceCounts()
	{
		try (LogLines log = new LogLines())
		{
			String id = instance();
			assertNull(InstanceTemplates.ticked(id, 1));
			started(id, "ENCOUNTER");

			assertNotNull(InstanceTemplates.ticked(id, GRACE));
			assertNotNull(InstanceTemplates.ticked(id, 1000));
			assertTrue(InstanceTemplates.isAdventure(id));
			assertEquals(0, warnings(log, id));
		}
	}

	@Test
	void theDaylightCheckDoesNotTakeAnInstanceForMissedOnItsOwn()
	{
		try (LogLines log = new LogLines())
		{
			String id = instance();
			for (int check = 0; check < 50; check++)
			{
				assertFalse(InstanceTemplates.isAdventure(id));
			}
			started(id, "ENCOUNTER");

			assertTrue(InstanceTemplates.isAdventure(id), "a started on its way when the first zombie looked at the sun");
			assertNotNull(InstanceTemplates.ticked(id, 1000));
			assertEquals(0, warnings(log, id));
		}
	}

	@Test
	void anInstanceTakenForMissedGetsNoRulesWhenItsStartedArrivesLate()
	{
		try (LogLines log = new LogLines())
		{
			String id = instance();
			InstanceTemplates.ticked(id, GRACE + 1);
			started(id, "ENCOUNTER");

			assertNull(InstanceTemplates.ticked(id, GRACE + 2), "no rules");
			assertFalse(InstanceTemplates.isAdventure(id), "no daylight change");
			assertEquals(1, warnings(log, id));
		}
	}

	@Test
	void readyWarnsOnceForAnInstanceWithoutAnEntryAndNeverForAStartedOne()
	{
		try (LogLines log = new LogLines())
		{
			String known = instance();
			String unknown = instance();
			started(known, "ENCOUNTER");

			InstanceTemplates.ready(known);
			InstanceTemplates.ready(unknown);
			InstanceTemplates.ready(unknown);

			assertEquals(0, warnings(log, known));
			assertEquals(1, warnings(log, unknown));
			assertTrue(InstanceTemplates.isAdventure(known));

			started(unknown, "ENCOUNTER");
			assertNull(InstanceTemplates.ticked(unknown, 1));
			assertFalse(InstanceTemplates.isAdventure(unknown));
		}
	}

	@Test
	void aStoppedEntryIsForgotten()
	{
		try (LogLines log = new LogLines())
		{
			String id = instance();
			started(id, "ENCOUNTER");
			InstanceTemplates.stopped(id);

			assertNull(InstanceTemplates.ticked(id, 1));
			assertFalse(InstanceTemplates.isAdventure(id));
			assertEquals(0, warnings(log, id));
		}
	}

	@Test
	void theSweepKeepsAnEntryWhoseDimensionDoesNotExistYet()
	{
		try (LogLines log = new LogLines())
		{
			String id = instance();
			started(id, "ENCOUNTER");
			for (long tick = 1; tick <= 1000; tick++)
			{
				InstanceTemplates.sweep(Set.of(), tick);
			}

			assertNotNull(InstanceTemplates.ticked(id, 1));
			assertEquals(List.of(), forgotten(log, id));
		}
	}

	@Test
	void theSweepForgetsAnEntryWhoseDimensionHasBeenGoneForAHundredTicks()
	{
		try (LogLines log = new LogLines())
		{
			String id = instance();
			started(id, "ENCOUNTER");
			InstanceTemplates.sweep(Set.of(id), 10);
			for (long tick = 11; tick <= 11 + GRACE - 1; tick++)
			{
				InstanceTemplates.sweep(Set.of(), tick);
			}
			assertNotNull(InstanceTemplates.ticked(id, 1), "gone since tick 11, 99 ticks at 110");

			InstanceTemplates.sweep(Set.of(), 11 + GRACE);
			assertNull(InstanceTemplates.ticked(id, 1));
			assertEquals(List.of("INFO Instance " + id + " has been gone for 100 ticks without a stopped event, forgetting it"), forgotten(log, id));

			for (long tick = 12 + GRACE; tick < 500; tick++)
			{
				InstanceTemplates.sweep(Set.of(), tick);
			}
			assertEquals(1, forgotten(log, id).size(), "one line");
			assertEquals(0, warnings(log, id));
		}
	}

	@Test
	void aDimensionThatIsBackStartsTheHundredTicksAgain()
	{
		try (LogLines log = new LogLines())
		{
			String id = instance();
			started(id, "ENCOUNTER");
			InstanceTemplates.sweep(Set.of(id), 1);
			InstanceTemplates.sweep(Set.of(), 2);
			InstanceTemplates.sweep(Set.of(id), 50);
			for (long tick = 51; tick <= 50 + GRACE; tick++)
			{
				InstanceTemplates.sweep(Set.of(), tick);
			}
			assertNotNull(InstanceTemplates.ticked(id, 1), "gone again since tick 51");

			InstanceTemplates.sweep(Set.of(), 51 + GRACE);
			assertNull(InstanceTemplates.ticked(id, 1));
			assertEquals(1, forgotten(log, id).size());
		}
	}

	@Test
	void aStoppedWithinTheGraceLeavesTheSweepNothingToForget()
	{
		try (LogLines log = new LogLines())
		{
			String id = instance();
			started(id, "ENCOUNTER");
			InstanceTemplates.sweep(Set.of(id), 1);
			InstanceTemplates.sweep(Set.of(), 2);
			InstanceTemplates.stopped(id);
			for (long tick = 3; tick < 500; tick++)
			{
				InstanceTemplates.sweep(Set.of(), tick);
			}

			assertEquals(List.of("INFO Instance " + id + " started as ENCOUNTER from template " + TEMPLATE), log.about(id));
		}
	}
}
