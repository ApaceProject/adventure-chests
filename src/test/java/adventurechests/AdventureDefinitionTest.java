package adventurechests;

import adventurechests.AdventureDefinition.Cell;
import adventurechests.AdventureDefinition.CellTest;
import adventurechests.AdventureDefinition.Invalid;
import adventurechests.AdventureDefinition.Rule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdventureDefinitionTest
{
	static final String TEMPLATE = "5a9cf7fd-81aa-5c81-aeda-99d40ea9cd6b";
	static final FakeStates STATES = new FakeStates();
	static final String CHEST = "{\"pos\": [-3, 51, -1], \"carrier\": \"minecraft:ochre_froglight[axis=z]\", \"rarity\": \"UNCOMMON\"}";
	static final String RED = "{\"pos\": [-2, 49, 0], \"is\": \"minecraft:red_wool\"}";
	static final String ORANGE = "{\"pos\": [-1, 49, 0], \"is\": \"minecraft:orange_wool\"}";

	static String definition(String chest, String rules)
	{
		return "{\"format\": 1, \"template\": \"" + TEMPLATE + "\", \"name\": \"Test\", \"chest\": " + chest + ", \"rules\": " + rules + ", \"gaps\": []}";
	}

	static String rules(String when, String then)
	{
		return "[{\"id\": \"chest\", \"when\": " + when + ", \"then\": " + then + "}]";
	}

	static String blocks(String... cells)
	{
		return "{\"blocks\": {\"cells\": [" + String.join(", ", cells) + "]}}";
	}

	static String withRule(String when)
	{
		return definition(CHEST, rules(when, "[{\"chest\": {}}]"));
	}

	static AdventureDefinition<String> parse(String json) throws Invalid
	{
		return AdventureDefinition.parse(json, TEMPLATE, STATES);
	}

	static void refused(String json, String expected)
	{
		Invalid invalid = assertThrows(Invalid.class, () -> parse(json));
		assertTrue(invalid.getMessage().contains(expected), () -> "the message is: " + invalid.getMessage());
	}

	@Test
	void readsTheServedMatchingWoolDefinition() throws IOException, Invalid
	{
		String json;
		try (InputStream inputStream = AdventureDefinitionTest.class.getResourceAsStream("/matching-wool.json"))
		{
			json = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
		}
		AdventureDefinition<String> definition = parse(json);

		assertEquals(TEMPLATE, definition.template);
		assertEquals("Matching Wool", definition.name);
		assertEquals(new Cell(-3, 51, -1), definition.chest.pos());
		assertEquals("minecraft:ochre_froglight[axis=z]", definition.chest.carrier());
		assertEquals(1, definition.rules.size());
		Rule<String> rule = definition.rules.get(0);
		assertEquals("chest", rule.id());
		assertEquals(10, rule.blocks().cells().size());
		assertEquals(10, rule.blocks().min());
		assertFalse(rule.blocks().latch());
		assertEquals(new Cell(-2, 49, 0), rule.blocks().cells().get(0).pos());
		assertEquals(1, rule.then().size());
		assertEquals("chest", rule.then().get(0).toString());
		assertEquals(List.of(new Cell(-3, 51, -1)), rule.then().get(0).cells());
	}

	@Test
	void cellsTestTheListedBlockAndProperties() throws Invalid
	{
		AdventureDefinition<String> definition = parse(withRule(blocks(
				"{\"pos\": [0, 50, 0], \"is\": \"minecraft:lever[powered=true]\"}",
				"{\"pos\": [1, 50, 0], \"is\": [\"minecraft:red_wool\", \"minecraft:orange_wool\"]}",
				"{\"pos\": [2, 50, 0], \"not\": \"minecraft:stone\"}",
				"{\"pos\": [3, 50, 0], \"not\": [\"minecraft:stone\", \"minecraft:air\"]}")));
		List<CellTest<String>> cells = definition.rules.get(0).blocks().cells();

		assertTrue(cells.get(0).test("minecraft:lever[face=wall,powered=true]"));
		assertFalse(cells.get(0).test("minecraft:lever[face=wall,powered=false]"));
		assertFalse(cells.get(0).test("minecraft:stone"));
		assertTrue(cells.get(1).test("minecraft:red_wool"));
		assertTrue(cells.get(1).test("minecraft:orange_wool"));
		assertFalse(cells.get(1).test("minecraft:air"));
		assertTrue(cells.get(2).test("minecraft:air"));
		assertFalse(cells.get(2).test("minecraft:stone"));
		assertTrue(cells.get(3).test("minecraft:red_wool"));
		assertFalse(cells.get(3).test("minecraft:air"));
	}

	@Test
	void minAndLatchAreRead() throws Invalid
	{
		Rule<String> rule = parse(withRule("{\"blocks\": {\"cells\": [" + RED + ", " + ORANGE + "], \"min\": 1, \"latch\": true}}")).rules.get(0);

		assertEquals(1, rule.blocks().min());
		assertTrue(rule.blocks().latch());
	}

	@Test
	void anEmptyWhenAndAnEmptyThenAreAllowed() throws Invalid
	{
		AdventureDefinition<String> definition = parse(definition(CHEST, "[{\"id\": \"stage\", \"when\": {}, \"then\": []}, {\"id\": \"chest\", \"when\": {}, \"then\": [{\"chest\": {}}]}]"));

		assertNull(definition.rules.get(0).blocks());
		assertTrue(definition.rules.get(0).then().isEmpty());
		assertEquals(2, definition.rules.size());
	}

	@Test
	void fieldsForTheReaderAreIgnored() throws Invalid
	{
		String json = "{\"format\": 1, \"template\": \"" + TEMPLATE + "\", \"world\": \"4c26d4be-019e-cf3f-4513-f93c212ba5db\", \"revision\": \"r3\", \"zipSha1\": \"c7fc5824\", \"name\": \"Test\","
				+ " \"chest\": {\"pos\": [-3, 51, -1], \"standIn\": [-1, 50, 1], \"replaces\": \"minecraft:air\", \"carrier\": \"minecraft:ochre_froglight[axis=z]\", \"rarity\": \"UNCOMMON\", \"source\": {\"status\": \"mapped\", \"ref\": \"x\", \"note\": \"y\"}, \"raritySource\": {\"status\": \"reconstruction\", \"basis\": \"z\"}},"
				+ " \"rules\": [{\"id\": \"chest\", \"when\": " + blocks(RED) + ", \"then\": [{\"chest\": {}}], \"partial\": \"what it leaves out\", \"source\": {\"status\": \"documented\", \"ref\": \"a\", \"extra\": 1}}],"
				+ " \"gaps\": [{\"kind\": \"described\", \"what\": \"a sound\", \"ref\": \"b\", \"extra\": true}]}";

		assertEquals(1, parse(json).rules.size());
	}

	@Test
	void refusesAnUnknownBlock()
	{
		refused(withRule(blocks("{\"pos\": [-2, 49, 0], \"is\": \"minecraft:red_wol\"}")), "Unknown block type 'minecraft:red_wol'");
		refused(withRule(blocks("{\"pos\": [-2, 49, 0], \"is\": [\"minecraft:red_wool\", \"minecraft:blue_wol\"]}")), "minecraft:blue_wol");
		refused(withRule(blocks("{\"pos\": [-2, 49, 0], \"not\": \"minecraft:lever[lit=true]\"}")), "lit=true");
	}

	@Test
	void refusesAnUnknownConditionKind()
	{
		refused(withRule("{\"colour\": {}}"), "when.colour is not a condition");
		refused(withRule("{\"dead\": {\"groups\": [\"wave\"]}}"), "when.dead is not a condition");
		refused(withRule("{\"blocks\": {\"cells\": [" + RED + "]}, \"after\": \"stage\"}"), "when.after is not a condition");
		refused(withRule("{\"mobsCleared\": true, \"after\": \"stage\"}"), "(blocks, mobsCleared, eaten)");
	}

	@Test
	void refusesAnUnknownAction()
	{
		refused(definition(CHEST, rules(blocks(RED), "[{\"set\": {\"cells\": [[0, 50, 0]], \"block\": \"minecraft:air\"}}]")), "set is not an action");
		refused(definition(CHEST, rules(blocks(RED), "[{\"chest\": {}, \"spawn\": {}}]")), "one action");
		refused(definition(CHEST, rules(blocks(RED), "[\"chest\"]")), "action 1");
	}

	@Test
	void refusesAChestActionItCannotRun()
	{
		refused(definition(CHEST, rules(blocks(RED), "[{\"chest\": {\"pos\": [0, 50, 0]}}]")), "the chest action takes no fields");
		refused(definition("null", rules(blocks(RED), "[{\"chest\": {}}]")), "no chest");
		refused("{\"format\": 1, \"template\": \"" + TEMPLATE + "\", \"rules\": " + rules(blocks(RED), "[{\"chest\": {}}]") + "}", "no chest");
	}

	@Test
	void refusesACarrierThatIsNotAChestBlock()
	{
		refused(definition("{\"pos\": [-3, 51, -1], \"carrier\": \"minecraft:stone\"}", rules(blocks(RED), "[{\"chest\": {}}]")), "minecraft:stone is not one of the chest blocks");
		refused(definition("{\"pos\": [-3, 51, -1], \"carrier\": \"minecraft:ochre_froglight[axis=y]\"}", rules(blocks(RED), "[{\"chest\": {}}]")), "chest.carrier");
		refused(definition("{\"pos\": [-3, 51, -1]}", rules(blocks(RED), "[{\"chest\": {}}]")), "chest.carrier");
	}

	@Test
	void refusesCellsThatAreNotCells()
	{
		refused(withRule(blocks("{\"pos\": [-2, 49], \"is\": \"minecraft:red_wool\"}")), "is not a cell");
		refused(withRule(blocks("{\"pos\": [-2, 49.5, 0], \"is\": \"minecraft:red_wool\"}")), "is not a whole number");
		refused(withRule(blocks("{\"pos\": [\"-2\", 49, 0], \"is\": \"minecraft:red_wool\"}")), "is not a whole number");
		refused(withRule(blocks("{\"pos\": [-2, 400, 0], \"is\": \"minecraft:red_wool\"}")), "outside the world");
		refused(definition("{\"pos\": [-3, -65, -1], \"carrier\": \"minecraft:ochre_froglight[axis=z]\"}", rules(blocks(RED), "[{\"chest\": {}}]")), "chest.pos -3 -65 -1 is outside the world");
		refused(withRule(blocks("{\"pos\": [-2, 49, 0], \"is\": \"minecraft:red_wool\", \"not\": \"minecraft:air\"}")), "is not {pos, is} or {pos, not}");
		refused(withRule(blocks("{\"pos\": [-2, 49, 0]}")), "is not {pos, is} or {pos, not}");
		refused(withRule(blocks("{\"pos\": [-2, 49, 0], \"is\": \"minecraft:red_wool\", \"colour\": \"red\"}")), "is not {pos, is} or {pos, not}");
		refused(withRule(blocks("{\"pos\": [-2, 49, 0], \"is\": []}")), "names no block");
		refused(withRule(blocks("{\"pos\": [-2, 49, 0], \"is\": 5}")), "is not a block state");
	}

	@Test
	void refusesABlocksConditionThatIsNotOne()
	{
		refused(withRule(blocks()), "has no cells");
		refused(withRule("{\"blocks\": {}}"), "cells");
		refused(withRule("{\"blocks\": {\"cells\": [" + RED + ", " + ORANGE + "], \"min\": 0}}"), "min 0 is not 1 to 2");
		refused(withRule("{\"blocks\": {\"cells\": [" + RED + ", " + ORANGE + "], \"min\": 3}}"), "min 3 is not 1 to 2");
		refused(withRule("{\"blocks\": {\"cells\": [" + RED + "], \"latch\": \"yes\"}}"), "latch");
		refused(withRule("{\"blocks\": {\"cells\": [" + RED + "], \"order\": true}}"), "when.blocks.order is not a field of blocks");
		refused(withRule("{\"blocks\": [" + RED + "]}"), "when.blocks");
	}

	@Test
	void refusesRulesWithoutAnIdOrTheirParts()
	{
		refused(definition(CHEST, "[{\"when\": {}, \"then\": []}]"), "rule 1");
		refused(definition(CHEST, "[{\"id\": \"\", \"when\": {}, \"then\": []}]"), "rule 1");
		refused(definition(CHEST, "[{\"id\": \"a\", \"when\": {}, \"then\": []}, {\"id\": \"a\", \"when\": {}, \"then\": []}]"), "rule a: the id is used twice");
		refused(definition(CHEST, "[{\"id\": \"a\", \"then\": []}]"), "rule a: when");
		refused(definition(CHEST, "[{\"id\": \"a\", \"when\": {}}]"), "rule a: then");
		refused(definition(CHEST, "{\"id\": \"a\"}"), "rules");
	}

	@Test
	void refusesAnotherFormatOrTemplate()
	{
		refused(withRule(blocks(RED)).replace("\"format\": 1", "\"format\": 2"), "format 2");
		refused(withRule(blocks(RED)).replace("\"format\": 1, ", ""), "format");
		refused(withRule(blocks(RED)).replace(TEMPLATE, "48a99935-9659-5ea2-b945-11dd61ce317a"), "template 48a99935-9659-5ea2-b945-11dd61ce317a");
		refused("[1, 2]", "not an object");
		refused("{\"format\": 1,", "not JSON");
	}

	@Test
	void readsTheIndex() throws Invalid
	{
		AdventureDefinition.Index index = AdventureDefinition.Index.parse("{\"format\": 1, \"manifestSha1\": \"c6c942504359f622f5d6a64ddd107653404fef99\", \"templates\": {"
				+ "\"" + TEMPLATE + "\": {\"world\": \"4c26d4be-019e-cf3f-4513-f93c212ba5db\", \"name\": \"Matching Wool\", \"pool\": null, \"needsDefinition\": true},"
				+ " \"0649bf77-6089-54b1-b0b3-b7ea722e1863\": {\"world\": \"1706dbb9-e34b-a338-1aca-4159821afa53\", \"name\": \"Rabbit Infestation\", \"pool\": \"uncommon\", \"needsDefinition\": false}}}");

		assertEquals("c6c942504359f622f5d6a64ddd107653404fef99", index.manifestSha1());
		assertEquals(Map.of(TEMPLATE, true, "0649bf77-6089-54b1-b0b3-b7ea722e1863", false), index.needsDefinition());
	}

	@Test
	void anIndexLineWithoutNeedsDefinitionNeedsNone() throws Invalid
	{
		AdventureDefinition.Index index = AdventureDefinition.Index.parse("{\"format\": 1, \"manifestSha1\": \"c6c942504359f622f5d6a64ddd107653404fef99\", \"templates\": {"
				+ "\"0649bf77-6089-54b1-b0b3-b7ea722e1863\": {\"world\": \"1706dbb9-e34b-a338-1aca-4159821afa53\", \"name\": \"Rabbit Infestation\", \"pool\": \"uncommon\"}}}");

		assertEquals(Map.of("0649bf77-6089-54b1-b0b3-b7ea722e1863", false), index.needsDefinition());
	}

	@Test
	void refusesAnIndexThatIsNotOne()
	{
		assertThrows(Invalid.class, () -> AdventureDefinition.Index.parse("{\"format\": 2, \"manifestSha1\": \"x\", \"templates\": {}}"));
		assertThrows(Invalid.class, () -> AdventureDefinition.Index.parse("{\"format\": 1, \"templates\": {}}"));
		assertThrows(Invalid.class, () -> AdventureDefinition.Index.parse("{\"format\": 1, \"manifestSha1\": \"x\", \"templates\": []}"));
		assertThrows(Invalid.class, () -> AdventureDefinition.Index.parse("{\"format\": 1, \"manifestSha1\": \"x\", \"templates\": {\"a\": {\"needsDefinition\": \"yes\"}}}"));
		assertThrows(Invalid.class, () -> AdventureDefinition.Index.parse("not json {"));
	}

	@Test
	void onlyACanonicalUuidIsATemplateId()
	{
		assertTrue(InstanceTemplates.isCanonical(TEMPLATE));
		assertFalse(InstanceTemplates.isCanonical(TEMPLATE.toUpperCase()));
		assertFalse(InstanceTemplates.isCanonical("5a9cf7fd-81aa-5c81-aeda-99d40ea9cd6"));
		assertFalse(InstanceTemplates.isCanonical("1-1-1-1-1"));
		assertFalse(InstanceTemplates.isCanonical("../config/adventure_chests/index"));
		assertFalse(InstanceTemplates.isCanonical(""));
	}
}
