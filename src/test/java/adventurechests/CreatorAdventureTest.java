package adventurechests;

import adventurechests.AdventureDefinition.Cell;
import adventurechests.AdventureDefinition.Events;
import adventurechests.AdventureDefinition.Invalid;
import adventurechests.AdventureDefinition.Message;
import adventurechests.AdventureDefinition.Rule;
import adventurechests.AdventureDefinition.SoundToAll;
import adventurechests.AdventureDefinition.Summon;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Apace Creator Mod's adventure.json — the file the buildplate launcher
 * copies into the config folder for every plate whose .buildplate carried
 * one. The desert dirt house (community code EI5-WP8) is the real one.
 */
class CreatorAdventureTest
{
        static final String TEMPLATE = "77a5a53c-74ef-5e0c-a25d-9d2ecdb4ab90";
        static final FakeStates STATES = new FakeStates();

        static AdventureDefinition<String> parse(String json) throws Invalid
        {
                return AdventureDefinition.parseCreator(json, TEMPLATE, STATES);
        }

        static String creator(String chest, String rarity, String rules)
        {
                return "{\"format\": 1, \"template\": \"__16\", \"name\": \"Test\", \"author\": \"someone\", \"rarity\": \"" + rarity + "\", \"chest\": " + chest + ", \"rules\": " + rules + "}";
        }

        @Test
        void readsTheDesertDirtHouse() throws IOException, Invalid
        {
                String json;
                try (InputStream inputStream = CreatorAdventureTest.class.getResourceAsStream("/desert-dirt-house-adventure.json"))
                {
                        json = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
                }
                AdventureDefinition<String> definition = parse(json);

                assertEquals("Underground Secrets", definition.name);
                assertEquals("__16", definition.template);
                // epic rarity -> the pearlescent epic adventure chest, and no cover:
                // the world hides the spot, the chest rules place the carrier
                assertEquals(new Cell(-1, 4, -4), definition.chest.pos());
                assertEquals("minecraft:pearlescent_froglight[axis=x]", definition.chest.carrier());
                assertNull(definition.chest.cover());
                assertFalse(definition.hidesChest());
                assertTrue(definition.start.isEmpty());

                assertEquals(5, definition.rules.size());

                // rule 1: playerJoined -> 4 husks (count becomes four summons)
                Rule<String> first = definition.rules.get(0);
                assertTrue(first.events().playerJoined());
                assertTrue(first.events().blockMined().isEmpty());
                assertEquals(4, first.then().size());
                long husks = first.then().stream().filter(action -> action instanceof Summon<String> summon && summon.entity().equals("minecraft:husk")).count();
                assertEquals(4, husks);

                // rule 2: playerJoined -> a message
                Rule<String> second = definition.rules.get(1);
                assertTrue(second.events().playerJoined());
                assertEquals(1, second.then().size());
                assertTrue(second.then().get(0) instanceof Message<String> message && message.text().startsWith("The guardians"));

                // rule 3: blockUsed -> a message
                Rule<String> third = definition.rules.get(2);
                assertEquals(List.of(new Cell(6, 3, 0)), third.events().blockUsed());
                assertEquals(1, third.then().size());
                assertEquals("message", third.then().get(0).toString());

                // rule 4: playerJoined -> 2 creepers
                Rule<String> fourth = definition.rules.get(3);
                long creepers = fourth.then().stream().filter(action -> action instanceof Summon<String> summon && summon.entity().equals("minecraft:creeper")).count();
                assertEquals(2, creepers);

                // rule 5: mobsCleared -> chest + message + three setBlocks — no cover needed
                Rule<String> cleared = definition.rules.get(4);
                assertTrue(cleared.mobsCleared());
                assertNull(cleared.blocks());
                assertEquals(5, cleared.then().size());
                assertTrue(cleared.then().stream().anyMatch(action -> action.toString().equals("chest")));
                assertEquals(3, cleared.then().stream().filter(action -> action.toString().equals("setBlocks")).count());
        }

        @Test
        void rarityPicksTheAdventureChest() throws Invalid
        {
                assertEquals("minecraft:ochre_froglight[axis=x]", AdventureDefinition.parseCreator(creator("{\"pos\": [0, 50, 0]}", "common", "[]"), TEMPLATE, STATES).chest.carrier());
                assertEquals("minecraft:ochre_froglight[axis=z]", AdventureDefinition.parseCreator(creator("{\"pos\": [0, 50, 0]}", "UNCOMMON", "[]"), TEMPLATE, STATES).chest.carrier());
                assertEquals("minecraft:verdant_froglight[axis=x]", AdventureDefinition.parseCreator(creator("{\"pos\": [0, 50, 0]}", "rare", "[]"), TEMPLATE, STATES).chest.carrier());
                assertEquals("minecraft:pearlescent_froglight[axis=x]", AdventureDefinition.parseCreator(creator("{\"pos\": [0, 50, 0]}", "epic", "[]"), TEMPLATE, STATES).chest.carrier());
                assertEquals("minecraft:pearlescent_froglight[axis=z]", AdventureDefinition.parseCreator(creator("{\"pos\": [0, 50, 0]}", "legendary", "[]"), TEMPLATE, STATES).chest.carrier());
                assertEquals("minecraft:pearlescent_froglight[axis=x]", AdventureDefinition.parseCreator(creator("{\"pos\": [0, 50, 0]}", "ePiC", "[]"), TEMPLATE, STATES).chest.carrier());
        }

        @Test
        void aChestWithoutChestRulesIsDiggable() throws Invalid
        {
                AdventureDefinition<String> definition = parse(creator("{\"pos\": [2, 50, 2]}", "common",
                                "[{\"id\": \"cb_0_1_0\", \"when\": {\"playerJoined\": true}, \"then\": [{\"message\": {\"text\": \"hi\"}}]}]"));
                assertEquals(2, definition.rules.size());
                Rule<String> dig = definition.rules.get(1);
                assertEquals(AdventureDefinition.CREATOR_CHEST_DIG_RULE, dig.id());
                assertEquals(List.of(new Cell(2, 50, 2)), dig.events().blockMined());
                assertEquals("chest", dig.then().get(0).toString());
        }

        @Test
        void aChestWithChestRulesIsNotDiggable() throws Invalid
        {
                AdventureDefinition<String> definition = parse(creator("{\"pos\": [2, 50, 2]}", "common",
                                "[{\"id\": \"cb_0_1_0\", \"when\": {\"mobsCleared\": true}, \"then\": [{\"chest\": {}}]}]"));
                assertEquals(1, definition.rules.size());
        }

        @Test
        void playSoundWithoutPositionReachesEveryone() throws Invalid
        {
                AdventureDefinition<String> definition = parse(creator(null, "common",
                                "[{\"id\": \"r\", \"when\": {\"playerJoined\": true}, \"then\": [{\"playSound\": {\"sound\": \"minecraft:block.lever.click\", \"volume\": 2.0}}, {\"playSound\": {\"sound\": \"minecraft:block.piston.extend\", \"pos\": [1, 50, 1]}}]}]"));
                assertNull(definition.chest);
                assertEquals(2, definition.rules.get(0).then().size());
                assertEquals("playSound", definition.rules.get(0).then().get(0).toString());
                assertTrue(definition.rules.get(0).then().get(0) instanceof SoundToAll<String>);
                assertEquals("sound", definition.rules.get(0).then().get(1).toString());
        }

        @Test
        void removesBlocksAndClearsMobsInAnArea() throws Invalid
        {
                AdventureDefinition<String> definition = parse(creator("{\"pos\": [2, 50, 2]}", "common",
                                "[{\"id\": \"r\", \"when\": {\"mobsClearedArea\": {\"from\": [-8, 40, -8], \"to\": [7, 60, 7]}, \"blockRemoved\": [[1, 50, 1]]}, \"then\": [{\"removeBlock\": {\"pos\": [1, 50, 1]}}]}]"));
                Rule<String> rule = definition.rules.get(0);
                assertTrue(rule.mobsCleared());
                assertNotNullRegion(rule);
                // blockRemoved became a live air check at the same cell
                assertEquals(1, rule.blocks().cells().size());
                assertEquals(new Cell(1, 50, 1), rule.blocks().cells().get(0).pos());
                assertTrue(rule.blocks().cells().get(0).test("minecraft:air"));
                assertFalse(rule.blocks().cells().get(0).test("minecraft:stone"));
                assertEquals("setBlocks", rule.then().get(0).toString());
        }

        private static void assertNotNullRegion(Rule<String> rule)
        {
                assertTrue(rule.mobs() != null && rule.mobs().region() != null);
        }

        @Test
        void chestFoundWaitsForTheCoverToBeMined() throws Invalid
        {
                AdventureDefinition<String> definition = parse(creator("{\"pos\": [2, 50, 2]}", "common",
                                "[{\"id\": \"r\", \"when\": {\"chestFound\": true, \"mobKilled\": [\"7f3d9a2e-1111-2222-3333-444455556666\"]}, \"then\": [{\"message\": {\"text\": \"close!\"}}]}]"));
                Rule<String> rule = definition.rules.get(0);
                assertEquals(List.of(new Cell(2, 50, 2)), rule.events().blockMined());
                assertEquals(List.of("7f3d9a2e-1111-2222-3333-444455556666"), rule.events().mobKilled());
        }

        @Test
        void refusesWhatItDoesNotKnow()
        {
                Invalid noRarity = assertThrows(Invalid.class, () -> parse(creator("{\"pos\": [0, 50, 0]}", "mythic", "[]")));
                assertTrue(noRarity.getMessage().contains("rarity mythic"));

                Invalid unknownCondition = assertThrows(Invalid.class, () -> parse(creator("{\"pos\": [0, 50, 0]}", "common",
                                "[{\"id\": \"r\", \"when\": {\"leverPulled\": true}, \"then\": [{\"chest\": {}}]}]")));
                assertTrue(unknownCondition.getMessage().contains("leverPulled"));

                Invalid unknownAction = assertThrows(Invalid.class, () -> parse(creator("{\"pos\": [0, 50, 0]}", "common",
                                "[{\"id\": \"r\", \"when\": {\"playerJoined\": true}, \"then\": [{\"doorOpen\": {}}]}]")));
                assertTrue(unknownAction.getMessage().contains("doorOpen"));

                Invalid noCondition = assertThrows(Invalid.class, () -> parse(creator("{\"pos\": [0, 50, 0]}", "common",
                                "[{\"id\": \"r\", \"when\": {}, \"then\": [{\"chest\": {}}]}]")));
                assertTrue(noCondition.getMessage().contains("when names no condition"));
        }

        @Test
        void theEventsOfARuleAreAnded() throws Invalid
        {
                AdventureDefinition<String> definition = parse(creator("{\"pos\": [2, 50, 2]}", "common",
                                "[{\"id\": \"r\", \"when\": {\"blockMined\": [[1, 50, 1], [2, 50, 2]], \"playerJoined\": true}, \"then\": [{\"message\": {\"text\": \"x\"}}]}]"));
                Events<String> events = definition.rules.get(0).events();
                assertEquals(List.of(new Cell(1, 50, 1), new Cell(2, 50, 2)), events.blockMined());
                assertTrue(events.playerJoined());
        }
}
