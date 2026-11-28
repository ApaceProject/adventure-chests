package adventurechests;

import adventurechests.AdventureDefinition.Action;
import adventurechests.AdventureDefinition.Blocks;
import adventurechests.AdventureDefinition.Cell;
import adventurechests.AdventureDefinition.Rule;

import java.util.ArrayList;
import java.util.List;

final class AdventureRules<S>
{
	static final int SAMPLE_TICKS = 5;
	static final int SETTLE_TICKS = 100;
	static final int MAX_FAILURES = 3;

	private final String instanceId;
	private final AdventureDefinition<S> definition;
	private final List<RuleState<S>> rules = new ArrayList<>();
	private boolean off = false;

	AdventureRules(String instanceId, AdventureDefinition<S> definition)
	{
		this.instanceId = instanceId;
		this.definition = definition;
		for (Rule<S> rule : definition.rules)
		{
			this.rules.add(new RuleState<>(rule));
		}
	}

	void tick(long tick, World<S> world)
	{
		if (this.off || tick % SAMPLE_TICKS != 0)
		{
			return;
		}

		for (RuleState<S> rule : this.rules)
		{
			if (rule.fired)
			{
				continue;
			}

			if (!rule.isLoaded(world))
			{
				rule.loadedSince = -1;
				rule.trueSamples = 0;
				continue;
			}
			if (rule.loadedSince < 0)
			{
				rule.loadedSince = tick;
			}

			if (!rule.running)
			{
				if (tick - rule.loadedSince < SETTLE_TICKS || !rule.sample(world))
				{
					continue;
				}
				rule.running = true;
			}

			this.run(rule, world);
			if (this.off)
			{
				return;
			}
		}
	}

	boolean hasFired(String ruleId)
	{
		for (RuleState<S> rule : this.rules)
		{
			if (rule.rule.id().equals(ruleId))
			{
				return rule.fired;
			}
		}
		return false;
	}

	boolean isOff()
	{
		return this.off;
	}

	private void run(RuleState<S> rule, World<S> world)
	{
		List<Action<S>> then = rule.rule.then();
		while (rule.next < then.size())
		{
			Action<S> action = then.get(rule.next);
			try
			{
				action.run(world);
			}
			catch (Throwable throwable)
			{
				rule.failures++;
				if (rule.failures >= MAX_FAILURES)
				{
					this.off = true;
					AdventureChests.LOGGER.error("Action {} ({}) of rule {} of {} failed {} times in instance {} ({}), the rules of that instance are off", rule.next + 1, action, rule.rule.id(), this.definition.name, rule.failures, this.instanceId, throwable.toString());
				}
				else
				{
					AdventureChests.LOGGER.warn("Action {} ({}) of rule {} of {} failed in instance {} ({}), it is tried again at the next evaluation", rule.next + 1, action, rule.rule.id(), this.definition.name, this.instanceId, throwable.toString());
				}
				return;
			}
			rule.next++;
			rule.failures = 0;
		}

		rule.running = false;
		rule.fired = true;
		AdventureChests.LOGGER.info("Rule {} of {} fired in instance {}", rule.rule.id(), this.definition.name, this.instanceId);
	}

	interface World<S>
	{
		boolean isLoaded(Cell cell);

		S get(Cell cell);

		void set(Cell cell, S state);
	}

	private static final class RuleState<S>
	{
		final Rule<S> rule;
		final List<Cell> cells;
		final boolean[] latched;

		long loadedSince = -1;
		int trueSamples = 0;
		boolean running = false;
		int next = 0;
		int failures = 0;
		boolean fired = false;

		RuleState(Rule<S> rule)
		{
			this.rule = rule;
			this.cells = rule.cells();
			this.latched = new boolean[rule.blocks() != null ? rule.blocks().cells().size() : 0];
		}

		boolean isLoaded(World<S> world)
		{
			for (Cell cell : this.cells)
			{
				if (!world.isLoaded(cell))
				{
					return false;
				}
			}
			return true;
		}

		boolean sample(World<S> world)
		{
			Blocks<S> blocks = this.rule.blocks();
			if (blocks == null)
			{
				return true;
			}

			int matched = 0;
			for (int index = 0; index < blocks.cells().size(); index++)
			{
				AdventureDefinition.CellTest<S> cell = blocks.cells().get(index);
				boolean holds = cell.test(world.get(cell.pos()));
				if (blocks.latch())
				{
					this.latched[index] |= holds;
					holds = this.latched[index];
				}
				if (holds)
				{
					matched++;
				}
			}

			if (matched < blocks.min())
			{
				this.trueSamples = 0;
				return false;
			}
			this.trueSamples++;
			return blocks.latch() || this.trueSamples >= 2;
		}
	}
}
