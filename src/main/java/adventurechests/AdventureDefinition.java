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
	final List<Action<S>> start;
	final List<Rule<S>> rules;

	AdventureDefinition(String template, String name, @Nullable Chest<S> chest, List<Action<S>> start, List<Rule<S>> rules)
	{
		this.template = template;
		this.name = name;
		this.chest = chest;
		this.start = start;
		this.rules = rules;
	}

	boolean hidesChest()
	{
		return this.chest != null && this.chest.cover() != null;
	}

	List<Action<S>> startSteps()
	{
		List<Action<S>> steps = new ArrayList<>();
		if (this.hidesChest())
		{
			steps.add(new CoverChest<>(this.chest));
		}
		steps.addAll(this.start);
		return steps;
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

		List<Action<S>> start = isMissing(definition.get("start")) ? List.of() : List.copyOf(actions(array(definition.get("start"), "start"), "start", chest, resolver, false));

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

		return new AdventureDefinition<>(template, name, chest, start, List.copyOf(rules));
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
		if (chest.has("cover") && chest.has("hidden"))
		{
			throw new Invalid("chest has both cover and hidden, which is its old name");
		}
		String coverKey = chest.has("cover") ? "cover" : "hidden";
		S cover = null;
		if (!isMissing(chest.get(coverKey)))
		{
			try
			{
				cover = resolver.plain(string(chest.get(coverKey), "chest." + coverKey));
			}
			catch (IllegalArgumentException exception)
			{
				throw new Invalid("chest." + coverKey + ": " + exception.getMessage());
			}
		}
		return new Chest<>(pos, carrierState, cover);
	}

	private static <S> Rule<S> rule(String id, JsonObject rule, @Nullable Chest<S> chest, Resolver<S> resolver) throws Invalid
	{
		String what = "rule " + id;

		Blocks<S> blocks = null;
		MobGate mobs = null;
		boolean eaten = false;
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
			else if (condition.getKey().equals("eaten"))
			{
				JsonElement value = condition.getValue();
				if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean())
				{
					throw new Invalid(what + ": when.eaten is not true");
				}
				if (!value.getAsBoolean())
				{
					throw new Invalid(what + ": when.eaten is false, leave the condition out instead");
				}
				eaten = true;
			}
			else
			{
				throw new Invalid(what + ": when." + condition.getKey() + " is not a condition this version knows (blocks, mobsCleared, eaten)");
			}
		}

		List<Action<S>> then = actions(array(rule.get("then"), what + ": then"), what, chest, resolver, true);

		if (mobs != null && chest != null && chest.cover() == null)
		{
			throw new Invalid(what + ": when.mobsCleared needs chest.cover (chest.hidden in older files), the block that fills the chest's cell until the mobs are cleared");
		}

		return new Rule<>(id, blocks, mobs, eaten, List.copyOf(then));
	}

	private static <S> List<Action<S>> actions(JsonArray array, String what, @Nullable Chest<S> chest, Resolver<S> resolver, boolean allowChest) throws Invalid
	{
		List<Action<S>> actions = new ArrayList<>();
		for (int index = 0; index < array.size(); index++)
		{
			JsonObject action = object(array.get(index), what + ": action " + (index + 1));
			if (action.size() != 1)
			{
				throw new Invalid(what + ": action " + (index + 1) + " must name one action");
			}
			Map.Entry<String, JsonElement> entry = action.entrySet().iterator().next();
			String name = what + ": the " + entry.getKey() + " action";
			switch (entry.getKey())
			{
				case "chest" ->
				{
					if (!allowChest)
					{
						throw new Invalid(what + ": chest is not an action of start, the chest is covered with chest.cover");
					}
					if (object(entry.getValue(), name).size() != 0)
					{
						throw new Invalid(what + ": the chest action takes no fields, it places chest.carrier at chest.pos");
					}
					if (chest == null)
					{
						throw new Invalid(what + ": a chest action, but the definition has no chest");
					}
					actions.add(new PlaceChest<>(chest));
				}
				case "setBlocks" -> actions.add(setBlocks(object(entry.getValue(), name), name, resolver));
				case "summon" -> actions.add(summon(object(entry.getValue(), name), name, resolver));
				case "sound" -> actions.add(sound(object(entry.getValue(), name), name, resolver));
				default -> throw new Invalid(what + ": " + entry.getKey() + " is not an action this version knows (chest, setBlocks, summon, sound)");
			}
		}
		return actions;
	}

	private static <S> SetBlocks<S> setBlocks(JsonObject action, String what, Resolver<S> resolver) throws Invalid
	{
		for (String key : action.keySet())
		{
			if (!key.equals("cells"))
			{
				throw new Invalid(what + "." + key + " is not a field of setBlocks (cells)");
			}
		}
		JsonArray array = array(action.get("cells"), what + ".cells");
		if (array.isEmpty())
		{
			throw new Invalid(what + " has no cells");
		}
		List<Cell> cells = new ArrayList<>();
		List<S> states = new ArrayList<>();
		for (JsonElement element : array)
		{
			JsonObject cell = element.isJsonObject() ? element.getAsJsonObject() : null;
			if (cell == null || !cell.has("pos") || !cell.has("block") || cell.size() != 2)
			{
				throw new Invalid(what + ": cell " + element + " is not {pos, block}");
			}
			Cell pos = cell(cell.get("pos"), what + ": cell", resolver);
			try
			{
				states.add(resolver.plain(string(cell.get("block"), what + ": cell " + pos + " block")));
			}
			catch (IllegalArgumentException exception)
			{
				throw new Invalid(what + ": cell " + pos + ": " + exception.getMessage());
			}
			cells.add(pos);
		}
		return new SetBlocks<>(List.copyOf(cells), List.copyOf(states));
	}

	private static <S> Sound<S> sound(JsonObject action, String what, Resolver<S> resolver) throws Invalid
	{
		for (String key : action.keySet())
		{
			if (!key.equals("sound") && !key.equals("pos") && !key.equals("volume") && !key.equals("pitch"))
			{
				throw new Invalid(what + "." + key + " is not a field of sound (sound, pos, volume, pitch)");
			}
		}
		String sound = string(action.get("sound"), what + ".sound");
		try
		{
			resolver.sound(sound);
		}
		catch (IllegalArgumentException exception)
		{
			throw new Invalid(what + ".sound: " + exception.getMessage());
		}
		double[] at = position(action.get("pos"), what + ".pos");
		Cell cell = new Cell((int) Math.floor(at[0]), (int) Math.floor(at[1]), (int) Math.floor(at[2]));
		if (!resolver.inWorld(cell))
		{
			throw new Invalid(what + ".pos " + cell + " is outside the world");
		}
		float volume = (float) number(action.get("volume"), 1.0, what + ".volume");
		float pitch = (float) number(action.get("pitch"), 1.0, what + ".pitch");
		if (volume <= 0.0F || volume > 4.0F)
		{
			throw new Invalid(what + ".volume " + volume + " is not above 0 and at most 4");
		}
		if (pitch < 0.5F || pitch > 2.0F)
		{
			throw new Invalid(what + ".pitch " + pitch + " is not 0.5 to 2");
		}
		return new Sound<>(sound, at[0], at[1], at[2], volume, pitch);
	}

	private static double[] position(@Nullable JsonElement pos, String what) throws Invalid
	{
		if (pos == null || !pos.isJsonArray() || pos.getAsJsonArray().size() != 3)
		{
			throw new Invalid(what + " " + pos + " is not a position [x, y, z]");
		}
		double[] at = new double[3];
		for (int index = 0; index < 3; index++)
		{
			JsonElement value = pos.getAsJsonArray().get(index);
			if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
			{
				throw new Invalid(what + " " + pos + " is not a position [x, y, z]");
			}
			at[index] = value.getAsDouble();
		}
		return at;
	}

	private static double number(@Nullable JsonElement element, double fallback, String what) throws Invalid
	{
		if (isMissing(element))
		{
			return fallback;
		}
		if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
		{
			throw new Invalid(what + " " + element + " is not a number");
		}
		return element.getAsDouble();
	}

	private static <S> Summon<S> summon(JsonObject action, String what, Resolver<S> resolver) throws Invalid
	{
		for (String key : action.keySet())
		{
			if (!key.equals("entity") && !key.equals("pos"))
			{
				throw new Invalid(what + "." + key + " is not a field of summon (entity, pos)");
			}
		}
		String entity = string(action.get("entity"), what + ".entity");
		try
		{
			resolver.entity(entity);
		}
		catch (IllegalArgumentException exception)
		{
			throw new Invalid(what + ".entity: " + exception.getMessage());
		}
		JsonElement pos = action.get("pos");
		if (pos == null || !pos.isJsonArray() || pos.getAsJsonArray().size() != 3)
		{
			throw new Invalid(what + ".pos " + pos + " is not a position [x, y, z]");
		}
		double[] at = new double[3];
		for (int index = 0; index < 3; index++)
		{
			JsonElement value = pos.getAsJsonArray().get(index);
			if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
			{
				throw new Invalid(what + ".pos " + pos + " is not a position [x, y, z]");
			}
			at[index] = value.getAsDouble();
		}
		Cell cell = new Cell((int) Math.floor(at[0]), (int) Math.floor(at[1]), (int) Math.floor(at[2]));
		if (!resolver.inWorld(cell))
		{
			throw new Invalid(what + ".pos " + cell + " is outside the world");
		}
		return new Summon<>(entity, at[0], at[1], at[2]);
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

		void entity(String id);

		void sound(String id);
	}

	record Cell(int x, int y, int z)
	{
		@Override
		public String toString()
		{
			return this.x + " " + this.y + " " + this.z;
		}
	}

	record Chest<S>(Cell pos, S carrier, @Nullable S cover)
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

	record CoverChest<S>(Chest<S> chest) implements Action<S>
	{
		@Override
		public List<Cell> cells()
		{
			return List.of(this.chest.pos());
		}

		@Override
		public void run(AdventureRules.World<S> world)
		{
			world.set(this.chest.pos(), this.chest.cover());
		}

		@Override
		public String toString()
		{
			return "cover";
		}
	}

	record SetBlocks<S>(List<Cell> positions, List<S> states) implements Action<S>
	{
		@Override
		public List<Cell> cells()
		{
			return this.positions;
		}

		@Override
		public void run(AdventureRules.World<S> world)
		{
			for (int index = 0; index < this.positions.size(); index++)
			{
				world.set(this.positions.get(index), this.states.get(index));
			}
		}

		@Override
		public String toString()
		{
			return "setBlocks";
		}
	}

	record Summon<S>(String entity, double x, double y, double z) implements Action<S>
	{
		@Override
		public List<Cell> cells()
		{
			return List.of(new Cell((int) Math.floor(this.x), (int) Math.floor(this.y), (int) Math.floor(this.z)));
		}

		@Override
		public void run(AdventureRules.World<S> world)
		{
			world.summon(this.entity, this.x, this.y, this.z);
		}

		@Override
		public String toString()
		{
			return "summon";
		}
	}

	record Sound<S>(String sound, double x, double y, double z, float volume, float pitch) implements Action<S>
	{
		@Override
		public List<Cell> cells()
		{
			return List.of(new Cell((int) Math.floor(this.x), (int) Math.floor(this.y), (int) Math.floor(this.z)));
		}

		@Override
		public void run(AdventureRules.World<S> world)
		{
			world.playSound(this.sound, this.x, this.y, this.z, this.volume, this.pitch);
		}

		@Override
		public String toString()
		{
			return "sound";
		}
	}

	record Region(Cell min, Cell max)
	{
		List<Cell> chunkCells()
		{
			List<Cell> cells = new ArrayList<>();
			for (int x = this.min.x(); ; x = Math.min(x + 16, this.max.x()))
			{
				for (int z = this.min.z(); ; z = Math.min(z + 16, this.max.z()))
				{
					cells.add(new Cell(x, this.min.y(), z));
					if (z == this.max.z())
					{
						break;
					}
				}
				if (x == this.max.x())
				{
					break;
				}
			}
			return cells;
		}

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

	record Rule<S>(String id, @Nullable Blocks<S> blocks, @Nullable MobGate mobs, boolean eaten, List<Action<S>> then)
	{
		Rule(String id, @Nullable Blocks<S> blocks, @Nullable MobGate mobs, List<Action<S>> then)
		{
			this(id, blocks, mobs, false, then);
		}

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
			if (this.mobs != null && this.mobs.region() != null)
			{
				cells.addAll(this.mobs.region().chunkCells());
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
