package adventurechests;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class AdventureDefinition<S>
{
	static final int FORMAT = 1;

	private static final Set<String> BLOCKS_FIELDS = Set.of("cells", "min", "latch");

	final String template;
	final String name;
	@Nullable
	final Chest<S> chest;
	final List<Rule<S>> rules;

	AdventureDefinition(String template, String name, @Nullable Chest<S> chest, List<Rule<S>> rules)
	{
		this.template = template;
		this.name = name;
		this.chest = chest;
		this.rules = rules;
	}

	boolean hidesChest()
	{
		return this.chest != null && this.chest.hidden() != null;
	}

	static <S> AdventureDefinition<S> parse(String json, String templateId, Resolver<S> resolver) throws Invalid
	{
		JsonElement root;
		try
		{
			root = JsonParser.parseString(json);
		}
		catch (RuntimeException exception)
		{
			throw new Invalid("not JSON: " + exception.getMessage());
		}
		if (!root.isJsonObject())
		{
			throw new Invalid("the definition is not an object");
		}
		JsonObject definition = root.getAsJsonObject();

		int format = integer(definition.get("format"), "format");
		if (format != FORMAT)
		{
			throw new Invalid("format " + format + ", this version reads format " + FORMAT);
		}
		String template = string(definition.get("template"), "template");
		if (!template.equals(templateId))
		{
			throw new Invalid("template " + template + ", the file is named for " + templateId);
		}
		String name = isMissing(definition.get("name")) ? templateId : string(definition.get("name"), "name");
		Chest<S> chest = isMissing(definition.get("chest")) ? null : chest(definition.get("chest"), resolver);

		List<Rule<S>> rules = new ArrayList<>();
		Set<String> ids = new HashSet<>();
		JsonArray array = array(definition.get("rules"), "rules");
		for (int index = 0; index < array.size(); index++)
		{
			JsonObject rule = object(array.get(index), "rule " + (index + 1));
			JsonElement id = rule.get("id");
			if (id == null || !id.isJsonPrimitive() || !id.getAsJsonPrimitive().isString() || id.getAsString().isEmpty())
			{
				throw new Invalid("rule " + (index + 1) + " has no id");
			}
			if (!ids.add(id.getAsString()))
			{
				throw new Invalid("rule " + id.getAsString() + ": the id is used twice");
			}
			rules.add(rule(id.getAsString(), rule, chest, resolver));
		}

		return new AdventureDefinition<>(template, name, chest, List.copyOf(rules));
	}

	private static <S> Chest<S> chest(JsonElement element, Resolver<S> resolver) throws Invalid
	{
		JsonObject chest = object(element, "chest");
		Cell pos = cell(chest.get("pos"), "chest.pos", resolver);
		String carrier = string(chest.get("carrier"), "chest.carrier");
		S carrierState;
		try
		{
			carrierState = resolver.carrier(carrier);
		}
		catch (IllegalArgumentException exception)
		{
			throw new Invalid("chest.carrier: " + exception.getMessage());
		}
		S hidden = null;
		if (!isMissing(chest.get("hidden")))
		{
			try
			{
				hidden = resolver.plain(string(chest.get("hidden"), "chest.hidden"));
			}
			catch (IllegalArgumentException exception)
			{
				throw new Invalid("chest.hidden: " + exception.getMessage());
			}
		}
		return new Chest<>(pos, carrierState, hidden);
	}

	private static <S> Rule<S> rule(String id, JsonObject rule, @Nullable Chest<S> chest, Resolver<S> resolver) throws Invalid
	{
		String what = "rule " + id;

		Blocks<S> blocks = null;
		MobGate mobs = null;
		for (Map.Entry<String, JsonElement> condition : object(rule.get("when"), what + ": when").entrySet())
		{
			if (condition.getKey().equals("blocks"))
			{
				blocks = blocks(condition.getValue(), what + ": when.blocks", resolver);
			}
			else if (condition.getKey().equals("mobsCleared"))
			{
				mobs = mobGate(condition.getValue(), what + ": when.mobsCleared", resolver);
			}
			else
			{
				throw new Invalid(what + ": when." + condition.getKey() + " is not a condition this version knows (blocks, mobsCleared)");
			}
		}

		List<Action<S>> then = new ArrayList<>();
		JsonArray actions = array(rule.get("then"), what + ": then");
		for (int index = 0; index < actions.size(); index++)
		{
			JsonObject action = object(actions.get(index), what + ": action " + (index + 1));
			if (action.size() != 1)
			{
				throw new Invalid(what + ": action " + (index + 1) + " must name one action");
			}
			Map.Entry<String, JsonElement> entry = action.entrySet().iterator().next();
			if (!entry.getKey().equals("chest"))
			{
				throw new Invalid(what + ": " + entry.getKey() + " is not an action this version knows (chest)");
			}
			if (object(entry.getValue(), what + ": the chest action").size() != 0)
			{
				throw new Invalid(what + ": the chest action takes no fields, it places chest.carrier at chest.pos");
			}
			if (chest == null)
			{
				throw new Invalid(what + ": a chest action, but the definition has no chest");
			}
			then.add(new PlaceChest<>(chest));
		}

		if (mobs != null && chest != null && chest.hidden() == null)
		{
			throw new Invalid(what + ": when.mobsCleared needs chest.hidden, the block that holds the chest's cell until the mobs are cleared");
		}

		return new Rule<>(id, blocks, mobs, List.copyOf(then));
	}

	private static <S> MobGate mobGate(JsonElement element, String what, Resolver<S> resolver) throws Invalid
	{
		if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean())
		{
			if (!element.getAsBoolean())
			{
				throw new Invalid(what + " is false, leave the condition out instead");
			}
			return new MobGate(null);
		}
		if (!element.isJsonObject())
		{
			throw new Invalid(what + " is not true or {\"within\": [[x, y, z], [x, y, z]]}");
		}
		JsonObject gate = element.getAsJsonObject();
		for (String key : gate.keySet())
		{
			if (!key.equals("within"))
			{
				throw new Invalid(what + "." + key + " is not a field of mobsCleared (within)");
			}
		}
		JsonArray corners = array(gate.get("within"), what + ".within");
		if (corners.size() != 2)
		{
			throw new Invalid(what + ".within " + corners + " is not two cells");
		}
		Cell first = cell(corners.get(0), what + ".within", resolver);
		Cell second = cell(corners.get(1), what + ".within", resolver);
		return new MobGate(new Region(
				new Cell(Math.min(first.x(), second.x()), Math.min(first.y(), second.y()), Math.min(first.z(), second.z())),
				new Cell(Math.max(first.x(), second.x()), Math.max(first.y(), second.y()), Math.max(first.z(), second.z()))));
	}

	private static <S> Blocks<S> blocks(JsonElement element, String what, Resolver<S> resolver) throws Invalid
	{
		JsonObject blocks = object(element, what);
		for (String key : blocks.keySet())
		{
			if (!BLOCKS_FIELDS.contains(key))
			{
				throw new Invalid(what + "." + key + " is not a field of blocks");
			}
		}

		List<CellTest<S>> cells = new ArrayList<>();
		JsonArray array = array(blocks.get("cells"), what + ".cells");
		if (array.isEmpty())
		{
			throw new Invalid(what + " has no cells");
		}
		for (JsonElement cell : array)
		{
			cells.add(cellTest(cell, what, resolver));
		}

		int min = isMissing(blocks.get("min")) ? cells.size() : integer(blocks.get("min"), what + ".min");
		if (min < 1 || min > cells.size())
		{
			throw new Invalid(what + ".min " + min + " is not 1 to " + cells.size());
		}
		JsonElement latch = blocks.get("latch");
		if (latch != null && !(latch.isJsonPrimitive() && latch.getAsJsonPrimitive().isBoolean()))
		{
			throw new Invalid(what + ".latch is not true or false");
		}

		return new Blocks<>(List.copyOf(cells), min, latch != null && latch.getAsBoolean());
	}

	private static <S> CellTest<S> cellTest(JsonElement element, String what, Resolver<S> resolver) throws Invalid
	{
		JsonObject cell = element.isJsonObject() ? element.getAsJsonObject() : null;
		if (cell == null || !cell.has("pos") || cell.has("is") == cell.has("not") || cell.size() != 2)
		{
			throw new Invalid(what + ": cell " + element + " is not {pos, is} or {pos, not}");
		}
		Cell pos = cell(cell.get("pos"), what + ": cell", resolver);
		boolean negated = cell.has("not");
		JsonElement wanted = cell.get(negated ? "not" : "is");

		List<JsonElement> states = new ArrayList<>();
		if (wanted.isJsonArray())
		{
			wanted.getAsJsonArray().forEach(states::add);
		}
		else
		{
			states.add(wanted);
		}
		if (states.isEmpty())
		{
			throw new Invalid(what + ": cell " + pos + " names no block");
		}

		List<Predicate<S>> tests = new ArrayList<>();
		for (JsonElement state : states)
		{
			if (!state.isJsonPrimitive() || !state.getAsJsonPrimitive().isString())
			{
				throw new Invalid(what + ": cell " + pos + ": " + state + " is not a block state");
			}
			try
			{
				tests.add(resolver.test(state.getAsString()));
			}
			catch (IllegalArgumentException exception)
			{
				throw new Invalid(what + ": cell " + pos + ": " + exception.getMessage());
			}
		}

		return new CellTest<>(pos, List.copyOf(tests), negated);
	}

	private static <S> Cell cell(@Nullable JsonElement element, String what, Resolver<S> resolver) throws Invalid
	{
		if (element == null || !element.isJsonArray() || element.getAsJsonArray().size() != 3)
		{
			throw new Invalid(what + " " + element + " is not a cell [x, y, z]");
		}
		JsonArray array = element.getAsJsonArray();
		Cell cell = new Cell(integer(array.get(0), what + " x"), integer(array.get(1), what + " y"), integer(array.get(2), what + " z"));
		if (!resolver.inWorld(cell))
		{
			throw new Invalid(what + " " + cell + " is outside the world");
		}
		return cell;
	}

	private static boolean isMissing(@Nullable JsonElement element)
	{
		return element == null || element.isJsonNull();
	}

	private static JsonObject object(@Nullable JsonElement element, String what) throws Invalid
	{
		if (element == null || !element.isJsonObject())
		{
			throw new Invalid(what + " is not an object");
		}
		return element.getAsJsonObject();
	}

	private static JsonArray array(@Nullable JsonElement element, String what) throws Invalid
	{
		if (element == null || !element.isJsonArray())
		{
			throw new Invalid(what + " is not a list");
		}
		return element.getAsJsonArray();
	}

	private static String string(@Nullable JsonElement element, String what) throws Invalid
	{
		if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
		{
			throw new Invalid(what + " is not a string");
		}
		return element.getAsString();
	}

	private static int integer(@Nullable JsonElement element, String what) throws Invalid
	{
		try
		{
			if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber())
			{
				return element.getAsBigDecimal().intValueExact();
			}
		}
		catch (ArithmeticException | NumberFormatException exception)
		{
			throw new Invalid(what + " " + element + " is not a whole number");
		}
		throw new Invalid(what + " " + element + " is not a whole number");
	}

	interface Resolver<S>
	{
		Predicate<S> test(String state);

		S carrier(String state);

		S plain(String state);

		boolean inWorld(Cell cell);
	}

	record Cell(int x, int y, int z)
	{
		@Override
		public String toString()
		{
			return this.x + " " + this.y + " " + this.z;
		}
	}

	record Chest<S>(Cell pos, S carrier, @Nullable S hidden)
	{
	}

	record CellTest<S>(Cell pos, List<Predicate<S>> states, boolean negated)
	{
		boolean test(S state)
		{
			for (Predicate<S> test : this.states)
			{
				if (test.test(state))
				{
					return !this.negated;
				}
			}
			return this.negated;
		}
	}

	record Blocks<S>(List<CellTest<S>> cells, int min, boolean latch)
	{
	}

	interface Action<S>
	{
		List<Cell> cells();

		void run(AdventureRules.World<S> world);
	}

	record PlaceChest<S>(Chest<S> chest) implements Action<S>
	{
		@Override
		public List<Cell> cells()
		{
			return List.of(this.chest.pos());
		}

		@Override
		public void run(AdventureRules.World<S> world)
		{
			world.set(this.chest.pos(), this.chest.carrier());
		}

		@Override
		public String toString()
		{
			return "chest";
		}
	}

	record Region(Cell min, Cell max)
	{
		boolean contains(Cell cell)
		{
			return cell.x() >= this.min.x() && cell.x() <= this.max.x()
					&& cell.y() >= this.min.y() && cell.y() <= this.max.y()
					&& cell.z() >= this.min.z() && cell.z() <= this.max.z();
		}
	}

	record MobGate(@Nullable Region region)
	{
	}

	record Mob(Object id, Cell cell)
	{
	}

	record Rule<S>(String id, @Nullable Blocks<S> blocks, @Nullable MobGate mobs, List<Action<S>> then)
	{
		boolean mobsCleared()
		{
			return this.mobs != null;
		}

		List<Cell> cells()
		{
			List<Cell> cells = new ArrayList<>();
			if (this.blocks != null)
			{
				for (CellTest<S> cell : this.blocks.cells())
				{
					cells.add(cell.pos());
				}
			}
			for (Action<S> action : this.then)
			{
				cells.addAll(action.cells());
			}
			return cells;
		}
	}

	record Index(String manifestSha1, Map<String, Boolean> needsDefinition)
	{
		static Index parse(String json) throws Invalid
		{
			JsonElement root;
			try
			{
				root = JsonParser.parseString(json);
			}
			catch (RuntimeException exception)
			{
				throw new Invalid("not JSON: " + exception.getMessage());
			}
			JsonObject index = object(root, "the index");
			int format = integer(index.get("format"), "format");
			if (format != FORMAT)
			{
				throw new Invalid("format " + format + ", this version reads format " + FORMAT);
			}
			String manifestSha1 = string(index.get("manifestSha1"), "manifestSha1");

			Map<String, Boolean> needsDefinition = new HashMap<>();
			for (Map.Entry<String, JsonElement> entry : object(index.get("templates"), "templates").entrySet())
			{
				JsonElement needs = object(entry.getValue(), "template " + entry.getKey()).get("needsDefinition");
				if (needs != null && !(needs.isJsonPrimitive() && needs.getAsJsonPrimitive().isBoolean()))
				{
					throw new Invalid("template " + entry.getKey() + ": needsDefinition is not true or false");
				}
				needsDefinition.put(entry.getKey(), needs != null && needs.getAsBoolean());
			}

			return new Index(manifestSha1, Map.copyOf(needsDefinition));
		}
	}

	static final class Invalid extends Exception
	{
		Invalid(String message)
		{
			super(message);
		}
	}
}
