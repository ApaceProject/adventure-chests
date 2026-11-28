# Adventure Chests

A small server-side Fabric mod for the persistent Fabric server that hosts buildplate instances.

Java has no adventure chest block, so the adventure worlds hold each chest as one of five froglight block states, and
the bridge shows those as adventure chests. When a player breaks one of them in an instance dimension
(`fountain:instance_<instanceId>`), the mod publishes an `adventureChestBroken` event on the instance's event bus queue,
`buildplate_<instanceId>`. The buildplate launcher passes it on to the API server, which decides what the chest is
worth. The mod itself knows nothing about rarities.

## Chest blocks

```
minecraft:ochre_froglight[axis=x]
minecraft:ochre_froglight[axis=z]
minecraft:verdant_froglight[axis=x]
minecraft:pearlescent_froglight[axis=x]
minecraft:pearlescent_froglight[axis=z]
```

Breaks of any other block, and breaks in any other dimension, are ignored.

## The event

Type `adventureChestBroken` on queue `buildplate_<instanceId>`, with JSON data:

```json
{"minecraftId":"<player uuid>","minecraftName":"<player name>","blockState":"minecraft:ochre_froglight[axis=x]","x":-2,"y":44,"z":1}
```

`minecraftId` and `minecraftName` are the player's game profile, as in the connector model's `FindPlayerIdRequest`.
Everything outside printable ASCII is escaped, since the event bus does not accept it.

Each break is also logged:

```
Chest block broken in instance <instanceId> at <x> <y> <z>: <block state> by <name> (<uuid>)
Sent adventureChestBroken to buildplate_<instanceId>
```

## Event bus

The bus address is read from `vienna-event-bus-address` in `server.properties`, which the buildplate launcher writes
for the Vienna mod. Without it the mod logs a warning once and reports nothing.

Events are sent from a thread of their own. The server thread only puts them in a queue of at most 64 events and never
waits for the bus. Each event gets a short connection of its own:

```
1 PUB
1 SEND buildplate_<instanceId>:adventureChestBroken:<data>
1 CLOSE
```

The bus answers the `SEND` with `1 ACK` or `1 ERR`. A connection that fails or closes without an answer is tried
three times, two seconds apart, and then given up with a warning. An `ERR` is logged and not retried. Queue names,
the type and the data are checked against the bus's own rules before they are queued, so the bus never gets a line it
would reject.

## The chest block drops nothing

In instance dimensions the five chest block states drop nothing. Fountain's Earth mode puts a broken block's drops
straight into the player's inventory, so without this the player would get the froglight. The bridge has no item
mapping for the froglights (`items_java.json` marks them `ignore`), so it translates the item to nothing, both for the
client and for the Earth inventory, and logs `Attempt to translate item with no mapping`. On the server the froglight
could still be placed again as a new adventure chest. The mod returns an empty list from
`AbstractBlock.getDroppedStacks` for these states, which is where both a block broken in survival mode and a block
destroyed by an explosion get their drops. Fountain's creative mode gives the player the block itself instead of its
drops, which this does not cover, but adventure instances run in survival mode.

## How it hooks in

It listens to Fabric API's `PlayerBlockBreakEvents.AFTER`. That event is invoked from
`ServerPlayerInteractionManager.tryBreakBlock` right after the block has been removed, which is before Fountain's Earth
mode cancels the rest of that method, so breaks by Earth players are seen as well.

The listener runs on the server thread. Everything in it is wrapped in a `try`/`catch (Throwable)`, so a failure is
logged and never reaches the server tick, and so is everything on the event bus thread.

The drops are changed by one mixin injected at the head of `AbstractBlock.getDroppedStacks`. Its mixin config is not
required and does not require the injection to succeed, so on a Minecraft version where the method looks different the
mixin is skipped and the server still starts.

## Chests that appear when the mobs are cleared

A rule can wait for the hostile mobs of an instance to be gone:

```json
"chest": {"pos": [-1, 52, 3], "carrier": "minecraft:verdant_froglight[axis=x]", "hidden": "minecraft:stone"},
"rules": [{"id": "chest", "when": {"mobsCleared": true}, "then": [{"chest": {}}]}]
```

`chest.hidden` is required with `mobsCleared`. At the first evaluation after the chest's chunk is loaded, the mod
replaces the chest block at `chest.pos` with `chest.hidden`. If that cell holds no chest block, the rules of the
instance are switched off and nothing is changed. The rule holds when at least one living `Monster` has been seen in
the instance dimension and none is left for two samples in a row (samples are 5 ticks apart, after the usual 100 tick
settle time). Mobs are only counted while a player is in the dimension. An adventure in which no hostile mob is seen in
240 samples is treated as cleared. `mobsCleared` can be combined with `blocks`, and both must hold. A definition without
`mobsCleared` is placed, evaluated and counted exactly as before; the entities of a world are only iterated for a rule
that has the condition.

Definitions are read from `config/adventure_chests/<templateId>.json`. If there is no such file, the mod looks for
`/adventure_chests/definitions/<templateId>.json` inside its jar. The jar holds the definitions of seven adventures
whose solution is to kill all the mobs (under their world uuid and, where there is one, under the id of their
repaired revision).

## Compatibility

Built against the versions the persistent Fabric server runs:

- Minecraft 1.20.4
- Fabric Loader 0.15.10
- Fabric API 0.97.0+1.20.4 (only `fabric-events-interaction-v0` is needed, nothing is bundled)
- Yarn 1.20.4+build.1

Minecraft and the Fabric API module are declared as `recommends` rather than `depends`, so a leftover jar can never
stop the server from starting. If the Fabric API module is missing, the mod logs a warning and does nothing.

## Building

Requires JDK 17.

```
./gradlew build
```

The jar is written to `build/libs/adventure-chests-<version>.jar`.

## Installing

Put the jar in the server template's `mods` directory next to the Fountain and Vienna mods and restart the
persistent Fabric server. The Buildplate Launcher copies the template's `mods` directory into the Fabric working
directory on every start, but never deletes anything there, so to remove the mod again delete the jar from both
places.
