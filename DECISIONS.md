# Design decisions log

Persistent record so future sessions understand why things are the way they are. Newest last.
Status: **Established** = matches the spec's design intent; **Provisional** = a tuning value or a
choice open to revision; **Deviation** = differs from the spec and needs the creator's approval.

### D-001 Core engine has zero Minecraft dependencies (Established)
`dev.magicmod.magic.core.*` imports nothing from Minecraft or NeoForge. Minecraft is reached only through
interfaces (`WorldView`, `MagicExecutor`). Reasons: spec §5 ("keep language interpretation independent from
rendering, physics, and animations"), automated testing without a game, and the ability to run the parser on
the client for instant feedback while the server re-validates.

### D-002 Roadmap order adjusted: language preview ships with Phase 0 (Deviation, low risk)
The spec puts the language engine in 0.1.1. It was built now because it was the only substantial system that
could be compiled and tested in an offline environment. Nothing from 0.1.0 (voice) was skipped; it is simply
not started. The in-game executor is a dry run, so no world-changing behaviour arrives early.

### D-003 Toolchain versions (Provisional)
NeoForge 21.1.220 (seen as a recent tested 1.21.1 build in public mod changelogs), ModDevGradle 2.0.141, Gradle
8.14.3, Java 21. These could not be resolved from inside the dev environment. If CI fails to resolve them, bump to
the latest 21.1.x / MDG 2.0.x.

### D-004 Vocabulary is data; operation semantics are code (Established)
`en_us.vocab` maps words to concepts (synonyms grow without code). `OperationRegistry` defines what an operation
*is*: channels, whether it creates matter, whether it selects from the world, base cost. Adding a registry entry
makes the operation available to every affinity that permits it (spec §3).

### D-005 Canonicalisation is structural, never sentence-based (Established)
Equivalences are rules over instruction fields ("MOVE with direction UP → RAISE"). This preserves spec §3/§5.2:
"Bring this rock upward" and "Lift this rock" become the same instruction without any hardcoded sentence.

### D-006 Unknown words reject the whole utterance (Established, may soften)
Spec §5.5 says unsupported words must not be ignored when that would change meaning. The current rule is stricter:
any unknown word rejects. This is safe but occasionally strict (e.g. "surface"). Future: a list of known-harmless
words and a "did you mean" suggestion.

### D-007 Selection vs destination for spatial phrases (Provisional heuristic)
After a material object, on an operation that selects from the world, AROUND / BELOW / BESIDE / BETWEEN / WITHIN /
NEAR describe *where to select* ("raise three stones around me"). All other relations, and every relation on
non-selecting operations, are *destinations* ("raise the stone above me", "hold it around me").

### D-008 "and" between nouns not yet supported (Provisional)
"Raise the stone and the dirt" is rejected with an explanation instead of being guessed. Material lists are planned.

### D-009 "That one too" acts on the new target only, then grows the group (Established)
Matches the spec §6.3 conversation: the second stone is raised, and "them" then refers to both.

### D-010 Bind in place vs bind together (Established)
"Bind … in place" (or bare "bind") = permanent binding (§10.2). "Bind … together" = connect (§5.1 Connection).

### D-011 Session phrases vs engine operations (Established)
Session-level phrases (awakening, "silence", "forget") are handled by `CastingSession`. "Be still", "release it",
"release all", "dispel" and "continue" are ordinary vocabulary going through the same interpreter. That keeps a
single magic system and lets them compose ("release them slowly" works later).

### D-012 Awakening accepts "here my will" (Established)
Speech recognisers often transcribe "hear" as "here". Only applies when the configured phrase is the default.

### D-013 Energy estimate is display-only until 0.1.4 (Established)
The numbers in `CostEstimator` are placeholders to exercise the stage, not balance values.

### D-014 Preview players are all Earth mages; state is not persisted (Established for Phase 0)
Persistent affinities, attributes and the revelation screen use NeoForge data attachments in 0.1.0.
Assignment logic already exists and only assigns implemented affinities (§7.2).

---
## 0.1.0 "Manifestation"

### D-015 Physics lives in the pure core; Minecraft only mirrors it (Established)
`core.physics` (bodies, spring-damper control, collision, geometry) and `core.execution` (scheduler, operations,
material-conservation rules) have no Minecraft imports. The entity owns a `MagicBody` and calls the same
`BodyRuntime.tick` the tests call. That is how 85 physical tests could run outside the game.

### D-016 Motion model (Provisional values, established approach)
Critically damped spring toward a goal. Stiffness scales with force × speed² / mass, acceleration with
force × speed / mass, and top speed with speed / √mass. Swept per-axis collision against the block grid, with
gravity only after release. Goals are never teleports; the largest per-tick step is capped (tested). Small per-body
variation (±10 % stiffness, 0–3 tick start delay) keeps groups from moving robotically (§17.4).

### D-017 Goal anchors: FIXED / CASTER / GAZE (Established)
Only HOLD and FOLLOW keep tracking the caster ("hold them above me"). Every other operation snapshots its
destination ("move it above me" goes there once). Selection regions are always fixed snapshots. This is the fix
for the 0.0.1 bug where "raise three stones around me" resolved to a follow_caster place (Update 1 §10).

### D-018 Selection vs destination by operation (Established; refines D-007)
For "positional" operations (hold, move, follow, arrange, push, pull, lower, still, bring, come, spread, stack) a
spatial phrase is always a destination: "hold three stones around me" places them around you. For other
world-selecting operations (raise, …) AROUND/BELOW/BESIDE/BETWEEN/WITHIN/NEAR after a material select:
"raise three stones around me" picks them from around you.

### D-019 Scheduling of "and" (Established)
"and" runs steps together unless the later step depends on the earlier: same objects AND (earlier creates them,
OR both use the same motion channel, OR the later one is bind/release/dispel). "then" always waits. "while" always
runs together. A newer movement goal supersedes an older one on the same object (the old task ends INTERRUPTED);
rotation is a separate channel and continues. Dependents of a failed step are cancelled.

### D-020 Material conservation (Established, non-negotiable)
EXISTING matter ends as exactly one block or one normal loot drop: never dust, never two. CREATED matter
ends as a block only through BIND; otherwise it crumbles, with no items ever. A failed bind keeps the object held.
Detach is transactional (block removed and entity added, or neither). Created matter is never saved to disk;
existing matter is, and settles back on load.

### D-021 Recovery drop uses normal loot (Established)
If a released real block can't settle, `Block.dropResources` drops what mining it would. Dropping the exact block
item would hand out free silk-touch (grass blocks, stone).

### D-022 "the stones" prefers what you already hold (Established)
A material named without a count ("arrange the stones", "let the stones follow me") refers to held objects of
that material when there are any. "more"/"another" ("raise three more stones") always picks new ones.

### D-023 Comparatives and superlatives (Established)
"faster"/"slower" scale an existing motion (they never stack a second rotation). "closest/farthest/largest/smallest"
and "one of them" pick group members. Ordering is relative to the caster; size compares material mass.

### D-024 Concise feedback by default (Established)
One grey line on acceptance ("Understood."), and one per completed operation ("Three stones raised."), sent when
the operation physically completes, not when it is parsed. `/magic debug` restores the full trace.

### D-025 Animations: selection now, rendering later (Deviation, approved path in spec §18.12)
`AnimationSelector` chooses gesture, intensity and aim from active operations and is tested. Drawing poses
needs a player-model hook (mixin) or an Epic Fight module. That waits until it can be done without broken visuals.

### D-026 Rate and safety limits (Provisional)
32 controlled objects, 16 per instruction and per creation, 16-block selection radius, 64-block movement and
control distance, 4 ticks between instructions, 32 active operations, created matter lifetime 10 minutes.
All in `config/magic-common.toml`.

### D-027 Never undermine the caster (Established)
Selection skips the block directly beneath the caster. Arrangements never plan cells inside the caster's body
(the plan is stepped out in front instead). Held formations keep ≥1.2 blocks from the caster. Impact damage
never hits the caster.
