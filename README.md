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
"chest": {"pos": [-1, 52, 3], "carrier": "minecraft:verdant_froglight[axis=x]", "cover": "minecraft:stone"},
"rules": [{"id": "chest", "when": {"mobsCleared": true}, "then": [{"chest": {}}]}]
```

`chest.cover` (read from `chest.hidden` in older files) is required with `mobsCleared`. It is the block that fills the
chest's cell until the rule holds. The first start step replaces the chest block at `chest.pos` with it, once the
chest's chunk is loaded. If that cell holds no chest block, the rules of the instance are switched off and nothing is
changed. The rule holds when at least one living `Monster` has been seen in the instance dimension and none is left
for two samples in a row (samples are 5 ticks apart, after the usual 100 tick settle time). Mobs are only counted
while a player is in the dimension; without one the count is unknown, which is neither clear nor seen. An adventure in
which no hostile mob is seen in 240 samples is treated as cleared. `mobsCleared` can be combined with `blocks`, and
both must hold. A definition without `mobsCleared` is placed, evaluated and counted exactly as before; the entities of
a world are only iterated for a rule that has the condition, and once per sample however many rules have it.
`mobsCleared: false` is refused. Instances run with `doMobSpawning` false, so nothing hostile is added to a gated
instance except by a `summon`, and a summoned mob counts for a rule that is still waiting.

To count only the mobs in an area, give the corners (cells, inclusive, in any order):

```json
"when": {"mobsCleared": {"within": [[2, 50, -10], [8, 58, -3]]}}
```

The mobs inside the area when the first of them is seen are the ones that count, and they count until they are dead,
wherever they walk. Mobs that come into the area later do not count.

## The Apace Creator Mod's adventures

A buildplate exported by the [Apace Creator Mod](https://github.com/ApaceProject/Apace-Creator-Mod) can carry an
`adventure.json` — its compiled rules, chest position and rarity. The buildplate launcher copies that entry, named for
the buildplate id, into `config/adventure_chests/` before the instance is created; the file's presence is what makes a
PLAY instance of such a plate run rules at all (the original Earth adventures keep running in ENCOUNTER and
PLAYER_ADVENTURE instances only, unchanged). A file that does not parse as this engine's own definition format is
tried as the creator's; both fail only with a logged reason, and the plate still plays without rules.

The creator format is converted on load:

- `chest` keeps its position; the carrier is the adventure chest of the file's `rarity`
  (`common`/`uncommon`/`rare`/`epic`/`legendary` pick the five chest blocks), and there is no cover — the world itself
  hides the spot, so a chest rule simply places the adventure chest when it holds. When no rule fires a chest action,
  a final `chest_dig` rule is synthesized that places the chest the moment the hiding cell is mined through, which is
  the creator's "found by digging".
- `when` conditions map onto the engine: `mobsClearedArea` becomes `mobsCleared` with `within`, `blockRemoved` and
  `blockReplaced` become live `blocks` checks (`is air`, `is <state>`), and the latched player events
  `blockMined`, `blockPlaced`, `blockUsed`, `mobKilled`, `chestFound` (the chest cell was mined through) and
  `playerJoined` are recorded per instance: breaks through `PlayerBlockBreakEvents`, uses through `UseBlockCallback`,
  mob deaths through a mixin on `LivingEntity#onDeath`, and placements by bracketing one block interaction
  (`ServerPlayerInteractionManager#interactBlock` — a cell whose block became another one was placed into; a lever
  that only changed state was not). `playerJoined` latches on the first tick any player is in the dimension. All
  events of one rule are ANDed, as the creator's engine does.
- `then` actions map too: `setBlock` and `removeBlock` become `setBlocks`, `spawnMob` with a count becomes that many
  `summon`s (up to 64), `playSound` with a position is `sound` and without one plays to every player in the dimension,
  and `message` sends a chat line to every player in the dimension. The engine's own action names keep working, so a
  hand-written hybrid is fine.

## Start steps and actions

A definition can have `start`, a list of actions that run once, in order, before any rule is sampled and after the
cells they touch are loaded. Covering the chest is the first of them. A step that fails is tried again at the next
evaluation without repeating the steps already done; three failures switch the rules of the instance off.

```json
"start": [{"setBlocks": {"cells": [{"pos": [-3, 61, -3], "block": "minecraft:oak_sapling[stage=0]"}]}}]
```

The actions, which a rule's `then` can use as well (`chest` only there):

- `setBlocks`: `cells` is a list of `{"pos": [x, y, z], "block": "<block state>"}`. A chest block is refused.
- `summon`: `{"entity": "minecraft:skeleton", "pos": [x, y, z]}`, the position can have decimals.
- `sound`: `{"sound": "minecraft:block.piston.extend", "pos": [x, y, z], "volume": 1, "pitch": 1}` plays a sound event
  at the position, to the players near it. Volume and pitch are optional.

## Waiting for a meal

`when.eaten: true` holds once a player in the instance has finished eating, whatever the food was. It can be combined
with `blocks` and `mobsCleared` like those two with each other, and `false` is refused. The meal is counted per
instance from the moment the dimension is first ticked, so a meal in another instance never counts. Nothing is written
to the server scoreboard: the objective the Earth server set after a meal is only read on the server, and the
scoreboard is shared by every instance.

```json
{"id": "zombie", "when": {"eaten": true}, "then": [{"summon": {"entity": "minecraft:zombie", "pos": [1, 35, -2]}}]}
```

In an instance whose definition has such a rule, players can also eat at any health. The server's Earth mode only lets
a player eat below maximum health (Vienna replaces `canConsume` with that test), so without this a meal at full
health is refused. Instances without such a rule keep that behaviour. The mod injects into `PlayerEntity.canConsume(boolean)` and
`PlayerEntity.eatFood(World, ItemStack)`; the start-up log says whether the hooks are in place.

The jar holds a definition for the reconstructed tutorial adventure, `42c2d6a1-23a0-5d0b-961f-2ae40335c84f`: a
skeleton when the first coal ore is mined, a zombie after a meal, and the rare chest once the zombie is dead. Every
position in it is a guess.

A block test in `when.blocks` compares only the properties it names, so `minecraft:lever[powered=true]` matches a lever
that is on whichever way it faces.

Definitions are read from `config/adventure_chests/<templateId>.json`. If there is no such file, the mod looks for
`/adventure_chests/definitions/<templateId>.json` inside its jar. The jar holds the definitions of eight adventures
that wait for all the mobs (under their world uuid and, where there is one, under the id of their repaired revision),
and of six that follow their walkthrough, each under its world uuid and its repaired revision id: Wood Fort (the caged
skeletons) and Frozen Library Tower (all mobs), Pyromaniac (the skeletons in one room), Chiseled Stone Falls (a
sapling that grows), Aqua Library (a lever that opens the wall of the chest niche) and The Viaduct (the water at the
end of the tunnel).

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
