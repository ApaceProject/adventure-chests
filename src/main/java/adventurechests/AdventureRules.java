package adventurechests;

import adventurechests.AdventureDefinition.Action;
import adventurechests.AdventureDefinition.Blocks;
import adventurechests.AdventureDefinition.Cell;
import adventurechests.AdventureDefinition.Mob;
import adventurechests.AdventureDefinition.Rule;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

final class AdventureRules<S>
{
        static final int SAMPLE_TICKS = 5;
        static final int SETTLE_TICKS = 100;
        static final int MAX_FAILURES = 3;
        static final int NO_HOSTILES_SAMPLES = 240;

        private final String instanceId;
        private final AdventureDefinition<S> definition;
        private final List<RuleState<S>> rules = new ArrayList<>();
        private boolean off = false;
        private final List<Action<S>> steps;
        private boolean started;
        private int startNext = 0;
        private int startFailures = 0;

        AdventureRules(String instanceId, AdventureDefinition<S> definition)
        {
                this.instanceId = instanceId;
                this.definition = definition;
                for (Rule<S> rule : definition.rules)
                {
                        this.rules.add(new RuleState<>(rule));
                }
                this.steps = definition.startSteps();
                this.started = this.steps.isEmpty();
        }

        void tick(long tick, World<S> world)
        {
                if (this.off || tick % SAMPLE_TICKS != 0)
                {
                        return;
                }

                if (!this.started && !this.begin(world))
                {
                        return;
                }

                Hostiles hostiles = new Hostiles(world);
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
                                if (tick - rule.loadedSince < SETTLE_TICKS || !rule.sample(world, hostiles))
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

        boolean waitsForMeal()
        {
                for (RuleState<S> rule : this.rules)
                {
                        if (rule.rule.eaten())
                        {
                                return true;
                        }
                }
                return false;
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

        private boolean begin(World<S> world)
        {
                for (Action<S> step : this.steps)
                {
                        for (Cell cell : step.cells())
                        {
                                if (!world.isLoaded(cell))
                                {
                                        return false;
                                }
                        }
                }

                AdventureDefinition.Chest<S> chest = this.definition.chest;
                if (this.startNext == 0 && this.definition.hidesChest() && !world.isChest(world.get(chest.pos())))
                {
                        this.off = true;
                        AdventureChests.LOGGER.warn("The chest of {} is not at {} in instance {}, so it is not covered and the rules of that instance are off", this.definition.name, chest.pos(), this.instanceId);
                        return false;
                }

                while (this.startNext < this.steps.size())
                {
                        Action<S> step = this.steps.get(this.startNext);
                        try
                        {
                                step.run(world);
                        }
                        catch (Throwable throwable)
                        {
                                this.startFailures++;
                                if (this.startFailures >= MAX_FAILURES)
                                {
                                        this.off = true;
                                        AdventureChests.LOGGER.error("Start step {} ({}) of {} failed {} times in instance {} ({}), the rules of that instance are off", this.startNext + 1, step, this.definition.name, this.startFailures, this.instanceId, throwable.toString());
                                }
                                else
                                {
                                        AdventureChests.LOGGER.warn("Start step {} ({}) of {} failed in instance {} ({}), it is tried again at the next evaluation", this.startNext + 1, step, this.definition.name, this.instanceId, throwable.toString());
                                }
                                return false;
                        }
                        this.startNext++;
                        this.startFailures = 0;
                }

                this.started = true;
                AdventureChests.LOGGER.info("The start of {} is done in instance {}, the chest is covered until its rules hold", this.definition.name, this.instanceId);
                return true;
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

                boolean isChest(S state);

                Optional<List<Mob>> hostiles();

                void summon(String entity, double x, double y, double z);

                void playSound(String sound, double x, double y, double z, float volume, float pitch);

                /** The creator's sound.play without a position: every player
                 * in the instance hears it around themselves. */
                void playSoundToAll(String sound, float volume, float pitch);

                /** The creator's message.show: a chat line to every player in
                 * the instance. */
                void message(String text);

                /** Whether any player is inside the instance right now. */
                boolean playerPresent();

                boolean wasMined(Cell cell);

                boolean wasPlaced(Cell cell);

                boolean wasUsed(Cell cell);

                boolean wasKilled(String mobId);

                int eaten();
        }

        private static final class Hostiles
        {
                private final World<?> world;
                private boolean read = false;
                private Optional<List<Mob>> mobs = Optional.empty();

                Hostiles(World<?> world)
                {
                        this.world = world;
                }

                Optional<List<Mob>> get()
                {
                        if (!this.read)
                        {
                                this.read = true;
                                this.mobs = this.world.hostiles();
                        }
                        return this.mobs;
                }
        }

        private static final class RuleState<S>
        {
                final Rule<S> rule;
                final List<Cell> cells;
                final boolean[] latched;

                long loadedSince = -1;
                int trueSamples = 0;
                int clearedSamples = 0;
                int emptySamples = 0;
                boolean seenHostile = false;
                boolean running = false;
                int next = 0;
                int failures = 0;
                boolean fired = false;
                boolean playerJoinedSeen = false;
                @Nullable
                Set<Object> members = null;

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

                int remaining(List<Mob> mobs)
                {
                        AdventureDefinition.Region region = this.rule.mobs().region();
                        if (region == null)
                        {
                                return mobs.size();
                        }
                        if (this.members == null)
                        {
                                Set<Object> inside = new HashSet<>();
                                for (Mob mob : mobs)
                                {
                                        if (region.contains(mob.cell()))
                                        {
                                                inside.add(mob.id());
                                        }
                                }
                                if (inside.isEmpty())
                                {
                                        return 0;
                                }
                                this.members = inside;
                                return inside.size();
                        }
                        int alive = 0;
                        for (Mob mob : mobs)
                        {
                                if (this.members.contains(mob.id()))
                                {
                                        alive++;
                                }
                        }
                        return alive;
                }

                boolean mobsCleared(Hostiles all)
                {
                        Optional<List<Mob>> mobs = all.get();
                        if (mobs.isEmpty())
                        {
                                this.clearedSamples = 0;
                                return false;
                        }
                        int hostiles = this.remaining(mobs.get());
                        if (hostiles > 0)
                        {
                                this.seenHostile = true;
                        }
                        if (!this.seenHostile && hostiles == 0 && ++this.emptySamples == NO_HOSTILES_SAMPLES)
                        {
                                this.seenHostile = true;
                                AdventureChests.LOGGER.warn("Rule {} waits for the hostile mobs to be cleared and none has been seen in {} samples, it treats them as cleared", this.rule.id(), NO_HOSTILES_SAMPLES);
                        }
                        this.clearedSamples = this.seenHostile && hostiles == 0 ? this.clearedSamples + 1 : 0;
                        return this.clearedSamples >= 2;
                }

                boolean sample(World<S> world, Hostiles hostiles)
                {
                        boolean mobs = !this.rule.mobsCleared() || this.mobsCleared(hostiles);
                        boolean eaten = !this.rule.eaten() || world.eaten() > 0;
                        boolean events = this.rule.events() == null || this.eventsHold(world);
                        Blocks<S> blocks = this.rule.blocks();
                        if (blocks == null)
                        {
                                return mobs && eaten && events;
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
                        return mobs && eaten && events && (blocks.latch() || this.trueSamples >= 2);
                }

                /** The creator's latched player events: every listed cell was
                 * mined / placed / used, every listed mob was killed (the
                 * server's recorders are append-only, so a held event stays
                 * held), and a player was seen in the instance at least once
                 * (latched here — playerJoined keeps holding after they
                 * leave). */
                private boolean eventsHold(World<S> world)
                {
                        AdventureDefinition.Events<S> events = this.rule.events();
                        if (events == null)
                        {
                                return true;
                        }
                        for (Cell cell : events.blockMined())
                        {
                                if (!world.wasMined(cell))
                                {
                                        return false;
                                }
                        }
                        for (Cell cell : events.blockPlaced())
                        {
                                if (!world.wasPlaced(cell))
                                {
                                        return false;
                                }
                        }
                        for (Cell cell : events.blockUsed())
                        {
                                if (!world.wasUsed(cell))
                                {
                                        return false;
                                }
                        }
                        for (String mobId : events.mobKilled())
                        {
                                if (!world.wasKilled(mobId))
                                {
                                        return false;
                                }
                        }
                        if (events.playerJoined())
                        {
                                this.playerJoinedSeen |= world.playerPresent();
                                if (!this.playerJoinedSeen)
                                {
                                        return false;
                                }
                        }
                        return true;
                }
        }
}
