# Changelog

All versions follow the roadmap in `SPECIFICATION.md`.

## 0.1.0 — Manifestation (2026-12-01)

**Build status: source only — not compiled in the development environment** (no network access to NeoForge/Mojang).
Build with the existing GitHub Actions workflow; **no workflow changes are required**. The Minecraft layer was
type-checked against stand-in API stubs; the pure-Java engine was compiled and tested (225/225 automated tests).

### Physical magic (new)
- **Magical block entity** (`magic:magic_block`). It renders the original block state (grass stays grass, deepslate
  stays deepslate), interpolates smoothly between server ticks, and trembles while loosening. It grows from fragments
  when created and shrinks into dust when crumbling. It is inert to attacks, pistons and fire.
- **Magical body model** (pure Java): identity, origin (existing / created), original block, origin cell, position,
  previous position, velocity, rotation, previous rotation, spin, controller, creator, group, goal, paused goal,
  steadiness, planned and bound cell, stability, and a lifecycle *set* (detaching, forming, controlled, moving,
  suspended, rotating, arranging, binding, released, falling, settling, dissipating), so compatible states overlap.
- **Detaching** existing earth: validated by tags, loosens for 8 ticks with dust and scraping sounds, then rises
  continuously from exactly its original position. Transactional: the block is removed and the object created
  together, or neither.
- **Motion**: critically damped spring control with mass-, force- and speed-dependent limits, swept collision
  against terrain, gravity after release, lean into acceleration, and subtle hover drift ("be still" nearly removes
  it). Groups are separated and staggered slightly so they don't move robotically.
- **Materials feel different**: dirt 0.7, stone 1.0, deepslate 1.35 relative mass. Sand and gravel shed more debris.
- **Manner is physical**: gently = slower, softer and quieter; quickly = faster and more responsive; violently =
  strong acceleration, more debris and impact potential. All bounded.
- **Operations implemented physically**: RAISE, LOWER (including "until resting", which stops on water surfaces),
  MOVE (directions, distances, places, gaze), PUSH, PULL, HOLD (fixed or player-relative), FOLLOW, ROTATE
  (updates, never duplicates), STILL / "stop rotating" / "be still", CONTINUE (resumes paused motion or spin),
  ARRANGE (line, wall, platform, pillar, ring, cube; together/apart clusters), BIND (permanent blocks), JOIN,
  CREATE (temporary earth/stone/sand/gravel/clay), RELEASE, DISPEL.
- **Geometry planner**: shapes sized by object count (3 stones = short wall, 12 = 6×2). Oriented across the
  caster's view, lifted out of obstacles, kept out of the caster's own body, and paths assigned to minimise crossing.
- **Binding**: waits for arrangement, then each object aligns to the grid, slows, settles (≤0.035 block final
  correction) and becomes an ordinary block in the same tick it disappears. Invalid placements (filled, protected,
  entity in the way, outside world/border, can't survive) keep the object held and say why.
- **Operation scheduler**: per-step tasks with WAITING → RUNNING → COMPLETED / FAILED / INTERRUPTED / CANCELLED.
  Dependency-aware "and", sequential "then", simultaneous "while". Newer movement supersedes older; dependents of
  failures are cancelled. Feedback separates *understood* (on accept) from *completed* (on physical arrival).
- **Release & recovery**: released real blocks fall, slide gently into their cell and become blocks again. If
  impossible they drop normal loot. Created matter crumbles on landing and never yields items.
- **Lifecycle safety**: death → magic collapses; logout / dimension change / cancel / out-of-range → real blocks
  are lowered and set down gently, created matter crumbles. Orphaned objects after a reload settle back into the
  world. Created matter is never saved to disk. Created matter crumbles after 10 minutes unbound.
- **Impact damage** from fast heavy objects: mass × speed, capped, once per contact, never the caster, PvP-aware.
- **Effects**: vanilla particles and sounds only (block fragments, falling dust, material hit/break/place/step
  sounds), scaled by mass, debris and speed, with a per-tick particle budget.
- **Animation architecture**: `AnimationSelector` chooses gesture (raise one/two hands, pull, push, rotate, shape,
  bind, sustain, release, strain), intensity and aim from active operations. It is visible in `/magic objects`;
  rendering on the player model is **not** implemented yet.
- **Energy hook**: every operation start and every sustained tick goes through an `EnergyPolicy`. Costs are still
  estimated and displayed but not charged.

### Language changes (grammar extended, nothing rebuilt)
- New words: `more`, `another`, `additional`, `extra` (adds to the group); `faster`, `slower`, `more quickly`
  (adjust an existing motion); `apart`, `close together`; `stack`, `pile`, `heap` (pillar);
  `closest/nearest`, `farthest/furthest`, `largest/biggest/heaviest`, `smallest/lightest`.
- New structures: "stop rotating" / "continue rotating" (operation of an operation); "to the left" / "toward the
  right" (direction after to/toward); "let the stones follow me" (object then "me"); "one of them" / "two of them";
  "the closest one".
- **Selection vs destination fix** (Update 1 §10): selection regions are always fixed snapshots. "hold / move /
  follow / arrange … around me" treat the phrase as a destination; "raise … around me" treats it as a selection.
- A material named without a count prefers objects you already hold of that material.
- Selection never takes the block directly under the caster.
- Executor results now distinguish accepted from rejected; unsupported physical operations reject the whole instruction.

### Commands
- New: `/magic objects` (live objects with position, velocity, rotation, goal, phases, binding, and the current
  pose), `/magic tasks` (scheduler), `/magic clear` (crumble your created matter), `/magic dryrun` (toggle).
- Changed: `/magic debug` now toggles *off* by default for concise output; `/magic release` releases physically;
  `/magic cancel` stops all operations and sets matter down safely.

### Data & config
- Block tags `#magic:material/stone|earth|sand|gravel|clay` and `#magic:immovable` (modpacks can extend them).
- Config gains physics (stiffness, speeds, acceleration, drift, spin), limits (Update 1 §21 values), effects
  (particles on/off, budget) and impact damage (on/off, scale, max).

### Automated tests (225, all passing; 12 consecutive runs stable)
- 140 language tests (all 0.0.1 tests preserved, plus 16 for new grammar).
- 85 physical-simulation tests running the real interpreter, scheduler, operations and physics in an in-memory
  block world, covering every Update 1 §24 item: no duplication on raise; re-raising moves the same object; groups
  are real objects; newer movement supersedes older; rotation coexists with movement; selection doesn't follow;
  fixed vs relative positions; arrange completes before bind; each object converts exactly once; invalid bind
  keeps matter; temporary matter can't become permanent; release settles or drops once; death/logout neither
  duplicate nor lose; unsupported ops fail safely. Also: continuity (no per-tick jump above the speed cap), no
  overshoot, mass ordering, manner ordering, hover drift range, geometry sizing, animation selection, and the
  full creek-bridge milestone.

## 0.0.1-phase0 — Build verification + language preview (2026-12-01)
Compiled successfully on GitHub Actions and launched in Minecraft 1.21.1 NeoForge (confirmed by the creator).
- Gradle/ModDevGradle project, NeoForge 21.1.220, Java 21, CI workflow.
- Compositional language engine: vocabulary, synonyms, grammar, instruction tree, canonicalisation, defaults,
  target resolution, working memory, Earth affinity validation, casting session, energy estimate, dry-run executor.
- `/magic say | cast | parse | memory | release | cancel | debug | reload`.
