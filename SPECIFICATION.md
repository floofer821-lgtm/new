# MAGIC — Minecraft Mod Development Specification

## 1. Your role and deliverables

You are the lead software developer, gameplay engineer, technical artist, animation developer, and systems architect for an ambitious Minecraft Java Edition magic mod named **Magic**.

I am the creator, gameplay designer, and playtester. I will provide creative direction, test compiled releases inside Minecraft, and report bugs or requested changes.

I do not intend to manually program, compile, configure a development workspace, or assemble the mod myself.

Your responsibility is to develop the mod, maintain its architecture, resolve dependencies, compile it, and deliver playable JAR files whenever your environment permits.

### Technical requirements

- Mod name: Magic
- Mod ID: magic
- Minecraft Java Edition: 1.21.1
- Mod loader: NeoForge
- Java version: Java 21
- Casting language: English
- Speech recognition: Local and offline
- Gameplay support: Singleplayer and eventually multiplayer
- Intended compatibility: Epic Fight, other content mods, shaders, and large modpacks
- Do not require players to have an AI subscription, API key, or internet connection during gameplay.

For every completed release, provide:

1. A compiled, installable JAR.
2. A ZIP containing the complete source code and build configuration.
3. A changelog.
4. Installation instructions, including any required dependencies.
5. Known issues and limitations.
6. A concise list of gameplay features I should test.

Do not present uncompiled Java source code as a playable JAR. Do not claim that a build or test succeeded unless it actually did.

Before implementation, verify that your environment can compile a NeoForge 1.21.1 mod. If it cannot, clearly explain the specific limitation.

Maintain a persistent development specification and project changelog within the source archive so future development sessions can understand all previous decisions.

---

# 2. Creative vision

Magic is an immersive, voice-powered magical simulation inspired by the relationship between language, intention, nature, and magic found in fantasy worlds such as Eragon.

However, this mod is not a recreation of Eragon, and it will not use a fictional language.

Players will speak ordinary English into their microphones to manipulate the Minecraft world.

The fundamental goal is to make magic feel like a natural property of reality rather than a collection of video game abilities.

Players should be able to use magic for peaceful, practical, creative, defensive, and devastating purposes.

Examples of peaceful applications:

- Raising stones from a riverbed to construct a bridge.
- Growing trees into living homes.
- Redirecting water to irrigate crops.
- Creating permanent stone structures without mining.
- Floating objects while constructing buildings.
- Creating warmth or illumination inside a home.
- Healing injured animals.
- Growing flowers.
- Creating magical transportation.
- Establishing protective enchantments around a settlement.

Examples of powerful applications:

- Raising enormous walls from the ground.
- Manipulating storms.
- Creating earthquakes.
- Redirecting rivers.
- Reshaping large areas of terrain.
- Creating destructive waves of elemental energy.
- Contesting another mage's control over an object.
- Performing elaborate rituals that require several minutes of continuous spoken instructions.

The same underlying systems must support both peaceful and destructive magic.

A player should be able to live as a peaceful woodland mage for an entire playthrough without ever needing to participate in magical combat.

---

# 3. The most important architectural principle

DO NOT implement magic as a list of predetermined spells with voice activation phrases.

For example, do not implement:

- "Raise stone" activates a Raise Stone spell.
- "Create wall" activates a Create Wall spell.
- "Throw rock" activates a Rock Projectile spell.

This approach would fundamentally undermine the purpose of the mod.

Instead, implement a compositional language system.

Words represent fundamental operations, materials, targets, quantities, properties, conditions, spatial relationships, and modifiers.

The engine combines these components into executable magical instructions.

For example:

"Raise three stones around me, rotate them slowly, and form a wall in front of me."

The interpreter should identify:

- Operation: Raise
- Material: Stone
- Quantity: Three
- Selection region: Around the caster
- Output: A group of three magical objects
- Secondary operation: Rotate
- Target: The previously created group
- Speed modifier: Slowly
- Subsequent operation: Shape or arrange
- Desired geometry: Wall
- Destination: In front of the caster

These instructions should be represented as structured data and passed to a shared magical execution engine.

Adding a new operation should make that operation available to every compatible material and affinity without requiring individual spell implementations.

The long-term objective is an enormous number of possible combinations arising from a relatively small number of fundamental magical operations.

Do not promise unrestricted human-level English comprehension. Implement a flexible, expandable grammar with recognized vocabulary, synonyms, and supported sentence structures.

---

# 4. Voice recognition

## 4.1 Local recognition

Use an offline English speech recognition system.

Vosk is a potential implementation, but evaluate its compatibility, recognition quality, native dependencies, licensing, and packaging requirements before committing to it.

The system must:

- Detect available microphones.
- Allow players to select an input device.
- Support microphone sensitivity settings.
- Recognize natural English speech.
- Support continuous casting sessions.
- Recognize pauses without immediately terminating a long ritual.
- Avoid blocking Minecraft's render thread or server tick thread.
- Process audio asynchronously.
- Avoid transmitting or storing raw microphone audio unnecessarily.
- Release microphone resources correctly when leaving the game.

The player must not need to manually install a complicated external development environment.

If a speech model or native library cannot reasonably be packaged inside the JAR, provide a straightforward installation mechanism and explain the dependency.

## 4.2 Awakening magic

The player activates magic by speaking an awakening phrase.

Proposed default:

"Hear my will."

This phrase should be configurable.

When magic is dormant, only awakening-phrase recognition should be active.

Once awakened, the player can speak magical instructions naturally.

The player must not be required to hold a key, equip a wand, open a spellbook, or select a spell from a menu.

Provide a configurable emergency cancellation key as a safety and debugging feature.

## 4.3 Casting session controls

Initial supported control phrases:

- "Hear my will." — Awaken magical listening.
- "Silence." — Stop listening for ordinary magical instructions.
- "Be still." — Stop the active target's movement while maintaining control.
- "Continue." — Resume a paused operation.
- "Release it." — End magical control over the selected target.
- "Release all." — Release all active controlled targets.
- "Forget." — Clear remembered references.
- "Dispel." — Terminate an appropriate selected magical effect.

Stopping speech recognition must not automatically release all sustained magic.

Existing magical effects continue according to their own rules until released, completed, exhausted, or interrupted.

## 4.4 Recognition reliability

Use finalized speech segments for irreversible actions.

Partial recognition may be displayed as temporary feedback but must not immediately modify the world.

Low-confidence or ambiguous recognition should request clarification or safely reject the instruction.

Speech recognition errors must not randomly cause destructive magical backfires.

Provide a text-based testing interface that feeds instructions into the exact same language interpreter. This is necessary for debugging, accessibility, and automated tests.

The text interface must not become a separate spell system.

---

# 5. Magical language architecture

Create a modular language interpreter with the following conceptual stages:

1. Receive recognized English text.
2. Normalize words and punctuation.
3. Recognize synonyms.
4. Tokenize the sentence.
5. Identify grammatical relationships.
6. Construct a structured instruction tree.
7. Resolve targets and contextual references.
8. Validate affinity permissions.
9. Validate material compatibility.
10. Calculate energy requirements.
11. Evaluate stability and environmental conditions.
12. Execute the instruction.
13. Update the player's magical working memory.

Keep language interpretation independent from rendering, physics, and animations.

## 5.1 Initial vocabulary

The following is the intended vocabulary foundation. Not every operation needs to be implemented in the first release.

### Creation

Create, summon, manifest, form.

### Movement

Raise, rise, lift, lower, move, push, pull, bring, send, rotate, turn, spin, follow.

### Shaping

Shape, flatten, stretch, compress, expand, arrange.

### Separation

Divide, split, fracture, break, shatter, disperse.

### Connection

Bind, join, merge, connect, attach.

### Transformation

Heat, cool, freeze, melt, transform.

### Growth

Grow, extend, bloom, regenerate.

### Control

Hold, suspend, stop, contain, redirect, sustain.

### Energy

Draw, gather, absorb, transfer, release.

### Destruction

Destroy, dissolve, extinguish, dispel.

### Quantities

One, two, three, several, all, half, double, and supported numerical expressions.

### Geometry

Wall, sphere, ring, pillar, line, platform, cube, dome.

### Spatial relationships

Above, beneath, around, between, within, beside, behind, before, toward, away.

### Intensity and movement modifiers

Slowly, gently, carefully, quickly, rapidly, violently.

### Logical relationships

And, then, while, until, when, if, unless, except, without.

## 5.2 Synonyms

Different expressions should map to the same fundamental operation.

For example:

- "Raise this stone."
- "Lift this rock."
- "Let this stone rise."
- "Bring this rock upward."

These should produce equivalent instructions where their meanings match.

Do not implement each sentence as a separate hardcoded spell.

## 5.3 Grammar

The interpreter must support combinations of:

- Action
- Material
- Target
- Quantity
- Direction
- Destination
- Shape
- Speed
- Intensity
- Duration
- Conditions
- Exclusions
- Previous operation outputs

Support sequential instructions and compatible simultaneous instructions.

Examples:

"Raise the stone, then shatter it."

"Raise the stone while rotating it."

"Create five stones and arrange them in a line."

"Hold the stone above me until I release it."

"And" should support compatible combined operations, with dependency ordering where necessary. "Then" should explicitly establish sequential execution.

Do not attempt to execute incompatible operations simultaneously without resolving the conflict.

## 5.4 State changes

Operations must modify the actual state of their targets.

For example:

"Create water, shape it into a sphere, freeze its surface, and suspend it above me."

The engine should recognize that the final object contains both liquid water and solid ice.

Later operations must use the updated material state rather than treating the object as an unchanged generic spell.

This is a long-term example requiring water and ice implementation.

## 5.5 Defaults and ambiguity

Allow simple instructions to use sensible defaults.

Proposed examples:

- "Rise." — Lift the selected object approximately one block.
- "Create stone." — Manifest one block-equivalent of stone.
- "Spin." — Rotate the active object at a moderate speed.
- "Come to me." — Move the active target toward a safe position near the caster.
- "Follow me." — Maintain a reasonable relative position near the caster.

Defaults must be configurable and consistently documented.

If an instruction is genuinely ambiguous, do not randomly select a target.

If multiple targets exist and the player says "Destroy it," resolve the intended target using context or request clarification.

Unsupported words should not silently be ignored when ignoring them would substantially change the meaning of an instruction.

---

# 6. Targeting and magical working memory

Magic must primarily be controlled through speech and where the player is looking.

Avoid requiring targeting menus.

## 6.1 Gaze targeting

Use raycasting to identify blocks, entities, magical objects, and world positions.

Capture the relevant gaze target when a spoken reference is made or its clause is confirmed, rather than using an unrelated later camera position.

Support targeting through:

- The crosshair.
- Nearby material selection.
- Relative directions.
- Specified distances.
- Remembered locations.
- Previously manipulated objects.
- Groups of objects.
- Named targets.
- Future conditional selections.

## 6.2 Reference meanings

- "This" — Current directly selected target.
- "That" — Object or location indicated by gaze.
- "It" — Most recently relevant singular target.
- "Them" — Most recently relevant group.
- "Here" — Caster's current world position.
- "There" — Selected world position.
- "Above me" — Position relative to the caster.
- "Around me" — Region centered on the caster.
- "Before me" — Position in front of the caster.
- "Everything" — Eligible targets within an established, limited region.

Distinguish fixed world positions from continuously updating player-relative positions.

"Hold the stone here" should maintain a fixed world location.

"Hold the stone above me" should follow the player's position.

"Move it there" should select a destination.

"Move it where I look" should continuously follow the player's gaze.

## 6.3 Working memory

Maintain per-player magical context.

Example interaction:

Player: "Raise this stone."

The selected stone becomes the active magical target.

Player: "Bring it closer."

The same stone moves toward the player.

Player: "Raise that one too."

A second stone is added to the relevant target group.

Player: "Bind them together."

The operation affects both stones.

Player: "Follow me."

The group follows the player.

Player: "Release all."

All controlled objects are released.

Context should not be shared accidentally between different players.

Eventually support naming magical objects and remembering multiple locations.

---

# 7. Magical affinities

Every player is born with one or more innate magical affinities.

An affinity determines which properties of reality the player can manipulate.

Affinities are not predefined spell lists.

For example, an earth mage and a gravity mage may both lift a stone, but they accomplish it through different underlying permissions and mechanisms.

## 7.1 Assignment

Affinities are randomly assigned when a player first enters a world.

They are immediately revealed to the player.

Affinities persist through death, logout, and world reloads.

Ordinary gameplay must not allow unrestricted rerolling.

Provide administrator and testing overrides.

The following rarity weights are provisional balancing values:

- One affinity: 95%
- Two affinities: 4.5%
- Three affinities: 0.45%
- Four affinities: 0.05%

Avoid duplicate affinities when assigning multiple affinities.

## 7.2 Proposed long-term roster

Common affinities:

- Earth
- Water
- Fire
- Air
- Nature
- Ice

Uncommon affinities:

- Lightning
- Metal
- Life
- Sound
- Light
- Shadow

Rare affinities:

- Gravity
- Blood
- Spirit
- Mind
- Crystal
- Decay

Legendary affinities:

- Space
- Time
- Void
- Creation

Proposed combined rarity weights:

- Common: 60%
- Uncommon: 27%
- Rare: 11%
- Legendary: 2%

These values must be configurable.

Rarer affinities should not automatically be superior in every situation.

The first playable prototype should implement Earth only, with a registry architecture that supports future affinities.

Do not create unusable placeholder affinities and randomly assign them to players.

## 7.3 Flight

Magical flight is possible only when the player's affinity and capabilities can logically support it.

Flight must emerge from magical operations rather than being a universal unlocked ability.

---

# 8. Innate attributes and progression

Players should possess individualized magical characteristics.

Proposed attributes:

- Capacity: Maximum internal mana.
- Potential: Upper limit of magical development.
- Sensitivity: Ability to access environmental energy.
- Control: Precision of magical operations.
- Recovery: Mana regeneration rate.
- Resilience: Resistance to magical backlash.
- Concentration: Ability to sustain complex or simultaneous effects.
- Efficiency: Energy required to perform operations.

A player's innate potential determines how far they can develop, while practice improves their actual capabilities.

Two players with the same affinity should be capable of developing different strengths.

Progression should reward meaningful use and experimentation.

Examples:

- Delicate manipulation improves control.
- Sustaining multiple objects improves concentration.
- Environmental energy use improves sensitivity.
- Efficient successful casting improves magical efficiency.

Avoid encouraging players to repeat a trivial action thousands of times to maximize progression.

Implement basic persistent attributes first. Advanced progression can be introduced later.

---

# 9. Hybrid magical energy

Magic draws from three sources.

## 9.1 Internal mana

A personal regenerating magical reserve.

Mana is consumed when initiating and sustaining operations.

## 9.2 Environmental energy

Energy drawn from the surrounding world.

Environmental availability depends on the player's affinity and surroundings.

Examples:

- Earth: Mountains, caves, stone-rich terrain.
- Water: Rivers, oceans, rain.
- Fire: Heat, deserts, lava, the Nether.
- Nature: Forests, vegetation, fertile terrain.
- Air: Open skies, high elevations, storms.

Environmental energy should provide meaningful geographical advantages.

Use a bounded, performant approximation rather than scanning enormous areas of the world every tick.

## 9.3 Life force

Players may intentionally sacrifice physical vitality to sustain powerful magic.

This should require explicit authorization through speech or a configured setting.

Do not automatically consume all of a player's health when their mana is exhausted.

## 9.4 Energy calculations

Energy requirements should account for:

- Material mass or volume.
- Material complexity and rarity.
- Movement distance.
- Acceleration and force.
- Duration.
- Precision.
- Number of simultaneous targets.
- Creation versus manipulation.
- Permanent binding.
- Environmental availability.
- Caster efficiency.

All numerical balance values should be configurable.

---

# 10. Matter creation and permanent binding

Players can create matter without possessing physical ingredients.

Creation still consumes magical energy.

Players may create valuable materials, including gold and diamonds, when their affinity permits it, but valuable materials must require substantially more energy.

Distinguish creation from manipulation.

"Raise stone" manipulates existing stone.

"Create stone" manifests new stone.

## 10.1 Unbound matter

Newly manifested matter is temporary.

It exists because magic sustains it.

Unbound matter must not become a permanent resource through mining, crafting, transferring, dropping, or other unintended interactions.

For the initial prototype, prevent ordinary harvesting or crafting of unbound magical matter.

## 10.2 Permanent binding

Players can make created matter permanent through an additional binding instruction.

Example:

"Create six stones, arrange them into a platform, and bind them in place."

Binding should consume additional energy.

Once successfully bound, ordinary material becomes permanent Minecraft blocks.

Permanent construction must use Minecraft's normal block grid.

Do not attempt permanent arbitrary smooth geometry in the initial implementation.

Magically controlled objects may move and rotate freely before binding.

When binding, align them smoothly to valid block positions before converting them.

Do not place blocks inside entities, overwrite protected structures, or duplicate material.

## 10.3 Persistent enchantments

Long-term development should support binding magical behaviors to objects and locations.

Examples:

"Bind this flame to the lantern, and let it burn without consuming the wood."

"Let these roots part whenever I approach."

"Let this stone barrier rise when a hostile creature approaches."

These effects require persistent instructions and an appropriate energy source.

Permanent ordinary matter does not require continued energy once binding is complete.

Persistent active enchantments may require ongoing energy.

---

# 11. Physical simulation

The visual and physical quality of magic is a major priority.

Do not make blocks teleport between positions.

Do not represent every effect as a projectile with a particle trail.

Create a reusable magical object system.

A magical object should conceptually contain:

- Unique identifier.
- Original material and block state.
- Position.
- Rotation.
- Linear velocity.
- Angular velocity.
- Mass.
- Dimensions.
- Current controller.
- Original creator.
- Active operations.
- Target position.
- Stability.
- Energy requirements.
- Binding status.
- Origin information.
- Lifetime and persistence information.

Additional material properties can be introduced later.

## 11.1 Detaching existing terrain

When a player raises an existing block:

1. Identify and validate the selected block.
2. Briefly animate the surrounding material shaking or loosening.
3. Release appropriate dust or debris particles.
4. Remove the original world block safely.
5. Create a corresponding magical object at the same position.
6. Preserve its material and appearance.
7. Accelerate it smoothly toward the intended position.

The transition must look continuous.

Avoid visibly deleting a block and spawning an unrelated object somewhere above it.

Handle block removal and entity creation transactionally to prevent duplication or permanent loss caused by errors.

Initially restrict manipulation to ordinary supported blocks. Exclude containers, block entities, multiblock machinery, and other complex blocks until safe handling is implemented.

## 11.2 Movement

Use continuous-looking movement with:

- Acceleration.
- Deceleration.
- Momentum.
- Velocity limits.
- Angular motion.
- Smooth interpolation.
- Damping.
- Gravity.
- Collision handling.

Use a server-authoritative simulation and client-side rendering interpolation.

A spring-damper controller or comparable bounded movement system is a suitable starting point for levitation and target following.

Avoid excessive oscillation or rubber-banding.

Minecraft's server simulation normally operates at 20 ticks per second, but visual movement should interpolate between simulation states to appear smooth at higher frame rates.

## 11.3 Material weight

Different materials should feel different.

Dirt should feel relatively light and loose.

Stone should feel heavy and deliberate.

Sand should feel granular.

Metal should feel dense and resistant.

Heavy objects should generally accelerate more slowly under equivalent magical force.

## 11.4 Sustained levitation

A suspended object should not look completely frozen.

Use subtle positional drift and rotational movement.

The amount of drift should depend on:

- Material.
- Caster control.
- Current stability.
- Object mass.
- Movement intensity.

A highly skilled mage should be able to hold an object almost perfectly still.

An inexperienced or unstable mage may cause visible trembling.

## 11.5 Rotation

Allow objects to rotate independently of their movement.

Support continuous rotation, orientation changes, and direction-based rotation.

Rotation must blend smoothly rather than snapping between angles.

## 11.6 Release and collision

When control is released, objects should retain appropriate momentum and fall under gravity.

Objects should collide with terrain and, where appropriate, entities.

Fast-moving heavy objects may cause impact damage.

Use bounded collision checks and velocity limits to prevent tunneling, excessive damage, or performance problems.

When an object comes to rest, resolve its placement safely.

Existing manipulated blocks should either settle into valid block positions or use a safe recovery behavior.

Temporary created matter should eventually dissipate unless bound.

---

# 12. Animation and visual direction

The visual quality of Magic is extremely important.

The intended aesthetic combines grounded natural magic with increasingly cinematic effects at higher levels of power.

Everyday magic should feel subtle, elegant, organic, and believable.

Legendary magic should feel enormous, atmospheric, and awe-inspiring.

Avoid making every action produce excessive glowing particles, enormous magical circles, or generic colorful explosions.

The environment itself should be the main spectacle.

## 12.1 Earth magic visual identity

Earth magic should emphasize physical weight.

When lifting stone:

- The ground subtly trembles.
- Small particles loosen from the material.
- The block detaches naturally.
- Dust falls downward as it rises.
- The object accelerates with believable weight.
- It may rotate slightly during movement.
- It gradually decelerates when reaching its destination.
- It remains suspended with subtle movement.

When moving earth gently, use minimal particles and soft sound.

When moving earth violently, use faster acceleration, more debris, stronger impact sounds, and more pronounced environmental reactions.

When binding stone into a structure, objects should rotate into alignment and settle into the block grid smoothly.

Avoid abrupt snapping whenever possible.

## 12.2 Future water magic

Water must not simply appear as floating blue cubes.

The eventual visual system should support:

- Connected streams.
- Curving ribbons.
- Flowing surfaces.
- Droplets.
- Smooth changes in direction.
- Spheres of water.
- Natural splashing.
- Fluid motion around obstacles where feasible.

Use simplified procedural geometry and particles rather than attempting an expensive full real-world fluid simulation.

Water should feel continuous and responsive.

## 12.3 Future fire magic

Fire should:

- Flicker naturally.
- Stretch in the direction of motion.
- Respond to airflow.
- Curl and disperse.
- Produce heat-related visual effects where appropriate.
- Vary in intensity according to energy.

Avoid representing all fire manipulation as ordinary fireballs.

## 12.4 Future air magic

Air should generally be subtle or invisible.

Reveal its movement through:

- Dust.
- Leaves.
- Mist.
- Grass and vegetation reactions where supported.
- Distortion effects where compatible.
- Environmental sound.
- Moving particles.

Powerful wind should visibly affect the surrounding environment.

## 12.5 Future nature magic

Nature magic should appear as accelerated natural growth.

Roots should extend.

Vines should unfurl.

Branches should grow outward.

Flowers should bloom progressively.

Avoid instantly replacing an empty area with a fully grown tree without any transitional animation.

## 12.6 Visual intensity

Calculate visual intensity from actual magical properties:

- Energy output.
- Material mass.
- Velocity.
- Area.
- Instability.
- Complexity.
- Duration.

Do not assign a single fixed visual effect to every operation.

Raising one stone should look modest.

Raising a hundred stones should look dramatically more powerful.

## 12.7 Player casting animations

Casting animations should be selected automatically according to the magical operations being performed.

Do not require players to manually trigger gestures.

Do not create a separate animation for every possible spoken sentence.

Create reusable animation categories.

### Awakening

The character subtly straightens or prepares their posture.

The hands relax into a casting-ready position.

This should be restrained rather than resembling an exaggerated transformation sequence.

### Raising

The character lifts one or both hands upward.

The palms may face upward or toward the target.

The gesture should communicate lifting weight.

Small objects require smaller gestures.

Large objects may require both arms and a stronger stance.

### Pulling

The character reaches toward the target and draws their hands inward.

The torso may lean backward slightly during stronger pulling operations.

### Pushing

The character extends one or both arms toward the destination.

Powerful pushes may involve a forward weight shift.

### Rotation

The character performs a controlled circular hand or arm gesture.

Continuous rotation may transition into a subtle sustained circular motion.

### Shaping

The character positions their hands as though molding an invisible physical object.

Compressing should bring the hands inward.

Expanding should move the hands outward.

### Sustaining

The character maintains a relaxed but purposeful magical posture.

Avoid constantly repeating a dramatic casting animation while an object is suspended.

### Binding

The character makes a deliberate settling or closing gesture.

The motion should correspond with the object aligning and becoming permanent.

### Releasing

The character relaxes their arms and returns to their ordinary posture.

### Instability

Hands or arms may tremble.

The stance may become strained.

The character may visibly struggle to maintain control.

### Legendary rituals

Long-term ritual animations should communicate prolonged concentration and effort.

The character may maintain a powerful stance, gradually raise their arms, or perform deliberate gestures during different ritual stages.

Do not repeatedly play a short attack animation throughout a multi-minute ritual.

## 12.8 Animation blending

Animations must blend smoothly between states.

For example:

Raise → sustain → pull → rotate → release.

Avoid abrupt pose changes.

Where technically feasible, use animation layers so the player can:

- Walk while sustaining magic.
- Turn their head.
- Look toward a target.
- Transition between magical operations.
- Continue ordinary movement.

Casting animations should not unnecessarily lock the player in place.

Support first-person and third-person presentation where feasible.

First-person animations should not constantly obstruct the player's view.

## 12.9 Epic Fight compatibility

Keep animation selection separate from the magic engine.

Epic Fight compatibility is a major intended feature.

Use a modular animation integration layer.

The base mod must not crash when Epic Fight is absent.

Do not claim Epic Fight compatibility until the actual supported version has been tested.

If Epic Fight animation integration requires a separate compatibility module or later development phase, preserve that architectural option.

## 12.10 Sound design

Sound is as important as particles.

Earth magic should use:

- Soft stone movement.
- Dirt shifting.
- Small debris sounds.
- Low rumbling for large-scale movement.
- Material-appropriate impact sounds.

Water should use flowing and splashing sounds.

Fire should use combustion and crackling.

Air should use wind and pressure-related sounds.

Nature should use subtle organic growth and vegetation sounds.

Small magic should remain relatively quiet.

Large magic should be audible from an appropriate distance.

Avoid repetitive loud casting sounds for every spoken word.

Use original assets or appropriately licensed assets.

---

# 13. Magical instability and backfires

Magic should be capable of failing dangerously.

However, microphone errors and parser failures must not be treated as intentional magical mistakes.

Instability should arise from recognized instructions that create actual magical strain.

Factors include:

- Excessive energy demands.
- Insufficient control.
- Conflicting operations.
- Excessive mass.
- Excessive force.
- Too many simultaneous effects.
- Interrupted rituals.
- Poorly defined boundaries.
- Environmental incompatibility.
- Contested control.

Instability should be communicated visually and audibly.

Possible warning signs:

- Trembling objects.
- Increasing positional drift.
- Irregular rotation.
- Cracks.
- Falling debris.
- Strained casting animations.
- Increasing rumbling.

Possible consequences:

- Loss of control.
- Premature collapse.
- Falling objects.
- Fracturing.
- Unintended dispersal.
- Magical exhaustion.
- Appropriate damage to the caster or surroundings.

Use bounded, predictable consequences.

Players should be able to respond to instability through additional instructions.

Examples:

"Reduce the force."

"Contain it."

"Hold it still."

"Release it."

Do not make every minor mistake catastrophic.

---

# 14. Magical conflicts and elemental reactions

## 14.1 Contested control

When two compatible mages attempt to control the same magical object, neither should automatically win.

Create a contest based on:

- Magical output.
- Control.
- Concentration.
- Distance.
- Affinity compatibility.
- Environmental advantages.
- Existing bindings.
- Available energy.

Contested objects may tremble, move between competing forces, or become unstable.

A weaker mage should sometimes be able to overcome a stronger mage through better control or environmental advantages.

This is a future multiplayer feature.

## 14.2 Material properties

Eventually, materials should possess properties such as:

- Mass.
- Density.
- Temperature.
- Moisture.
- Conductivity.
- Structural integrity.
- Physical state.
- Flammability.
- Biological properties.

Operations should act on these properties.

For example, freezing water changes its physical state and therefore changes which operations are available.

## 14.3 Elemental reactions

Future examples:

- Heat can evaporate water.
- Sufficient heat can melt compatible stone.
- Water can cool molten material.
- Electricity can travel through conductive water.
- Air can redirect or disperse fire.
- Cold can affect plant growth.

Implement these as shared reaction rules rather than predefined combination attacks.

---

# 15. Legendary rituals

Powerful magic should not be activated merely by saying a short phrase such as "Create earthquake."

Legendary magic requires a combination of:

- Detailed incantations.
- Sufficient magical energy.
- Concentration.
- Environmental conditions.
- Appropriate affinity.
- Defined scope and boundaries.
- Preparation where necessary.

Some rituals may take several minutes to complete.

Length alone must not increase power.

Longer rituals are powerful because the caster is establishing more complex instructions, accumulating energy, defining boundaries, and maintaining concentration.

A player repeating meaningless words should not gain unlimited power.

Example conceptual earthquake ritual:

"Hear my will. Let my influence reach into the earth beneath this land. Extend it beneath the surrounding forest, from this hill to the river beyond. Draw strength from the stone below and gather it beneath the surface. Let the foundations fracture and let the force travel outward in successive waves. Keep the force within these boundaries and spare the ground beneath my feet. Let the earth tremble."

This is an example of the desired language system, not a mandatory hardcoded incantation.

Players should eventually be able to discover historical rituals in manuscripts and invent entirely new rituals using the same magical laws.

Large-scale effects must be processed within strict server performance limits.

---

# 16. User interface

The HUD should be minimal and immersive.

During ordinary gameplay, display only necessary information.

## 16.1 Affinity revelation

When a player first enters a world, briefly reveal their innate affinity.

The presentation should be elegant and restrained.

Example:

YOUR AFFINITY

EARTH

"The foundations of the world answer to you."

Use subtle typography, fading transitions, and appropriate ambient effects.

Do not interrupt gameplay with a complicated mandatory character creation interface.

## 16.2 Casting HUD

Provide:

- A small listening-state indicator.
- A thin mana bar.
- Temporary subtitles showing recognized speech.
- Brief feedback for rejected or ambiguous instructions.

Avoid large spell wheels and permanent menus.

## 16.3 Debugging interface

Provide an optional detailed testing overlay displaying:

- Microphone status.
- Recognition confidence where available.
- Recognized text.
- Parsed operations.
- Selected targets.
- Active magical objects.
- Current energy costs.
- Stability.
- Current animation state.
- Rejection reasons.

This is essential because I will be testing compiled JARs and reporting problems without directly examining source code.

---

# 17. Persistence and death

Save player affinities and innate characteristics persistently.

When a player dies:

- Active controlled magic collapses or releases safely.
- Temporary created matter dissipates.
- Permanently bound ordinary matter remains.
- Persistent bound enchantments survive according to their own energy and ownership rules.

Handle logout, dimension changes, chunk unloading, server shutdown, and world reloads.

Do not allow active magical objects to duplicate when a player disconnects or a world reloads.

Use explicit ownership and lifecycle rules.

---

# 18. Technical architecture

Organize the project into independent systems.

Suggested modules:

- Speech recognition
- Audio device management
- Casting session management
- Language normalization
- Vocabulary registry
- Grammar parser
- Instruction representation
- Target resolution
- Magical working memory
- Affinity registry
- Material registry
- Operation registry
- Magical object management
- Physics simulation
- Energy management
- Instability management
- Reaction registry
- Binding and persistence
- Ritual management
- Animation selection
- Rendering
- Particles and sound
- Networking
- Configuration
- Debugging
- Compatibility integrations

Use appropriate NeoForge APIs for Minecraft 1.21.1.

Do not invent APIs or assume that methods from older Minecraft versions remain available.

Verify dependencies against their actual versions.

Keep client-only audio, rendering, and animation code separate from dedicated-server code.

For multiplayer, recognize speech on the player's client and send validated structured requests to the server.

The server must independently validate permissions, targets, energy, range, and operation limits.

Never trust a client to directly modify server-side blocks or entities.

Use bounded processing for:

- Number of controlled objects.
- Selection radius.
- Operation frequency.
- Ritual area.
- Persistent enchantments.
- Particle counts.
- Collision checks.
- Network updates.

Make appropriate limits configurable.

Avoid unnecessary world scans and unbounded per-tick processing.

Design for compatibility with large modpacks.

---

# 19. Development roadmap

Do not attempt to implement the entire long-term specification in a single release.

The following staged development plan is mandatory unless a technical dependency requires a clearly explained adjustment.

## Phase 0 — Build verification

Create the smallest valid NeoForge 1.21.1 mod.

Verify:

- Gradle configuration.
- Java 21 compatibility.
- NeoForge dependencies.
- Mod metadata.
- Successful compilation.
- Correct JAR packaging.

Provide the compiled test JAR and source ZIP.

## Version 0.1.0 — Awakening

Implement:

- Offline speech recognition.
- Microphone selection.
- Configurable awakening phrase.
- Casting session states.
- Persistent player data.
- Earth affinity for testing.
- Affinity revelation.
- Basic HUD.
- Recognized speech feedback.
- Text-based testing interface.
- Emergency cancellation.

The primary purpose is to establish that the voice system works reliably inside Minecraft.

## Version 0.1.1 — Understanding

Implement:

- Modular vocabulary.
- Synonym normalization.
- Structured grammar.
- Instruction representation.
- Gaze targeting.
- Context memory.
- Pronouns.
- Quantities.
- Basic spatial relationships.
- Chained instructions.
- Debugging output.

Do not hardcode complete spoken sentences as spells.

## Version 0.1.2 — Manifestation

Implement:

- Earth block selection.
- Safe terrain detachment.
- Magical block objects.
- Smooth movement.
- Levitation.
- Rotation.
- Target following.
- Momentum.
- Gravity.
- Collision.
- Safe release.
- Material-specific particles and sounds.

This is the first release where physical manipulation should become visibly playable.

## Version 0.1.3 — Creation

Implement:

- Temporary earth and stone creation.
- Multiple magical objects.
- Basic geometric arrangements.
- Walls.
- Platforms.
- Lines.
- Permanent binding.
- Smooth alignment into ordinary Minecraft blocks.
- Resource duplication prevention.

## Version 0.1.4 — Consequence

Implement:

- Internal mana.
- Basic environmental energy.
- Operation costs.
- Sustaining costs.
- Innate attributes.
- Stability.
- Controlled backfires.
- Death behavior.
- Save and reload handling.

## Version 0.1.5 — Expression

Implement:

- Automatic casting animation selection.
- Smooth animation transitions.
- Improved first-person and third-person presentation.
- Material-specific sound design.
- Visual intensity scaling.
- Additional polish.
- Performance optimization.
- Initial Epic Fight compatibility investigation and implementation where feasible.

## Version 0.2.0 and later

Gradually introduce:

- Water.
- Fire.
- Air.
- Additional affinities.
- Randomized affinity distribution.
- Advanced shaping.
- Material transformations.
- Elemental reactions.
- Magical contests.
- Persistent enchantments.
- Conditional magic.
- Rituals.
- Environmental magical infrastructure.
- Advanced progression.

Do not add new affinities at the expense of the reliability of the foundational systems.

---

# 20. Acceptance tests

A release should not be described as complete unless its relevant acceptance criteria have been verified or clearly identified as untested.

Test the following throughout development:

1. Minecraft launches successfully.
2. The mod appears correctly in the mod list.
3. Microphone devices are detected.
4. The awakening phrase activates listening.
5. Ordinary conversation while dormant does not cast magic.
6. The emergency cancellation mechanism works.
7. Recognized speech is displayed accurately.
8. Equivalent synonyms produce equivalent instructions.
9. Gaze targeting selects the correct block.
10. Pronouns resolve to the intended previous target.
11. Chained instructions execute in the correct order.
12. Unsupported instructions fail safely.
13. Existing blocks detach without duplication.
14. Magical objects move smoothly.
15. Objects rotate without snapping.
16. Objects follow valid targets.
17. Released objects retain appropriate momentum.
18. Collision handling prevents obvious clipping.
19. Temporary matter cannot become permanent through exploits.
20. Bound matter survives world reloads.
21. Energy costs are applied consistently.
22. Backfires arise from magical instability rather than recognition errors.
23. Death correctly clears active magic.
24. Persistent player data survives death and reloads.
25. Client-only features do not crash dedicated servers.
26. Missing optional compatibility mods do not cause crashes.
27. Performance remains acceptable within configured limits.

Create automated tests for the language interpreter wherever possible.

Include tests involving unfamiliar combinations of known vocabulary to demonstrate that the system is genuinely compositional.

---

# 21. Ultimate gameplay milestone

The first major milestone is not an earthquake, a massive firestorm, or a collection of flashy combat abilities.

It is this experience:

A player walks up to a creek.

They look toward the nearby earth and speak:

"Hear my will."

"Raise the earth."

The ground loosens. Several stones rise naturally, shedding dust as they float.

The player looks across the water.

"Spread them across the creek."

The stones smoothly move into a horizontal arrangement.

"Lower them gently."

They settle toward the water.

"Bind them in place."

The stones align with the Minecraft block grid and become a permanent bridge.

The player walks across the bridge they created using nothing but their voice.

No spellbook.

No predefined bridge spell.

No crafting recipe.

No spell selection menu.

Just language, intention, physical matter, and magic.

If the foundational engine can accomplish this reliably, it can eventually support much more complicated and powerful interactions.

---

# 22. Begin development

Read and understand this entire specification before implementing anything.

Treat it as the authoritative creative direction for the project.

Distinguish established design decisions from provisional numerical values and future features.

Do not silently replace the compositional language system with hardcoded voice commands.

Do not silently remove major features because they are difficult.

If a technical limitation requires changing an important design decision, explain the limitation and propose alternatives before committing to that change.

You may make reasonable implementation decisions that do not alter the intended gameplay.

First:

1. Evaluate whether your environment can compile and package a NeoForge 1.21.1 mod.
2. Identify a suitable offline speech recognition implementation and its packaging requirements.
3. Establish the modular project architecture.
4. Begin Phase 0 build verification.
5. Produce a compiled JAR and complete source ZIP if your environment supports doing so.

Do not respond only with another conceptual roadmap. Begin actual implementation where your tools and environment permit.

Our long-term objective is to create one of the most immersive, flexible, and physically expressive voice-powered magic systems possible within Minecraft.


---

<!-- ===================== UPDATE 1 SPECIFICATION (0.1.0) ===================== -->

# MAGIC — UPDATE 1: MANIFESTATION

## 1. Previous release results

The previous release, `magic-0.0.1-phase0.jar`, successfully compiled using GitHub Actions and successfully launched inside Minecraft Java 1.21.1 NeoForge.

I personally tested the mod in Minecraft.

The following instructions were successfully interpreted:

- "Raise this stone."
- "Raise this rock."
- "Raise three stones around me and rotate them slowly."
- "Move them five blocks upward."
- "Arrange them into a wall and bind them in place."

The language engine successfully demonstrated:

- Synonym recognition.
- Gaze-based block targeting.
- Material recognition.
- Quantity recognition.
- Multiple operations within one sentence.
- Contextual references such as "it" and "them."
- Directional movement.
- Numerical distances.
- Speed modifiers.
- Group selection.
- Geometry recognition.
- Simulated binding.
- Estimated energy calculations.

The current release uses simulated execution through the DryRunExecutor. No actual physical world manipulation occurs.

For Update 1, we are moving from simulated magic to real, physically manifested magic.

Preserve the existing working language engine. Do not rebuild it unnecessarily or replace it with hardcoded spells.

---

# 2. Update information

**Update name:** Manifestation

**Proposed version:** 0.1.0

**Minecraft:** Java Edition 1.21.1

**Mod loader:** NeoForge

**Java:** Java 21

**Implemented affinity:** Earth

The primary objective is to allow players to manipulate existing earth, create temporary earth-based matter, move it freely, shape it into structures, and permanently bind it into ordinary Minecraft blocks.

The existing `/magic say` interface should remain the primary testing method until microphone recognition is implemented.

Everything implemented in this update must eventually work with voice recognition without requiring the physical execution engine to be rewritten.

---

# 3. Non-negotiable architectural requirement

Magic is not a collection of predetermined spells.

Do not implement separate spells for:

- Rock throwing.
- Earth walls.
- Floating stones.
- Stone platforms.
- Earth bridges.
- Rotating boulders.

These must emerge naturally from reusable fundamental operations.

For example:

"Raise three stones, move them forward, arrange them into a wall, and bind them in place."

This instruction should execute through four fundamental operations:

1. RAISE
2. MOVE
3. ARRANGE
4. BIND

The same MOVE operation should work whether the target is one stone, ten stones, a previously arranged structure, or eventually a compatible material belonging to another affinity.

The existing language interpreter should construct instructions. The physical execution engine should execute those instructions.

Rendering, animation, physics, language interpretation, and affinity permissions must remain separate systems.

---

# 4. Functional magical execution engine

Replace or supplement the DryRunExecutor with a functional, server-authoritative execution system.

Retain dry-run functionality for debugging and automated language tests.

When an instruction is issued through `/magic say`, supported operations should now physically affect the world.

The execution engine must:

- Receive structured instructions from the existing interpreter.
- Resolve real world targets.
- Validate material and affinity permissions.
- Create and manage physical magical objects.
- Execute movement and transformation operations.
- Track ongoing operations across game ticks.
- Maintain contextual references to actual magical objects.
- Return accurate success or failure information.
- Safely reject unsupported operations.
- Prevent duplication and unintended material loss.

Do not report that an operation succeeded merely because the parser understood it.

Distinguish between:

- Instruction understood.
- Instruction accepted.
- Operation started.
- Operation completed.
- Operation rejected.
- Operation interrupted.

For example, a binding operation should not be reported as completed before the material has physically settled into valid block positions.

---

# 5. Magical object system

Implement a reusable magical object entity or equivalent server-authoritative representation.

Each magical object should contain the information necessary for future affinities and operations.

Include, where appropriate:

- Unique persistent identifier.
- Material type.
- Original Minecraft block state.
- Original world position.
- Current position.
- Previous position.
- Rotation.
- Previous rotation.
- Linear velocity.
- Angular velocity.
- Mass.
- Dimensions.
- Current controller.
- Original creator.
- Active movement target.
- Active rotation target.
- Active operations.
- Group membership.
- Creation origin.
- Binding status.
- Physical stability.
- Lifecycle state.

Distinguish existing world matter from magically created temporary matter.

Suggested lifecycle states:

- Detaching.
- Controlled.
- Moving.
- Suspended.
- Rotating.
- Arranging.
- Binding.
- Released.
- Falling.
- Settled.
- Dissipating.

Compatible operations may coexist. For example, a stone should be capable of moving, rotating, and following the caster simultaneously.

Do not implement lifecycle states in a way that prevents compatible operations from overlapping.

---

# 6. Detaching earth from the world

When the player looks at an ordinary stone block and enters:

`/magic say raise this stone`

The following should occur:

1. The selected block is validated.
2. The block visibly begins loosening from the surrounding terrain.
3. Small dust and debris particles appear.
4. The original block is safely removed from the world.
5. A corresponding magical object appears at precisely the original block position.
6. The object smoothly accelerates upward.
7. The object gradually decelerates as it reaches the intended height.
8. The object remains suspended under magical control.

The transition from world block to magical object should look continuous.

The block must not visibly disappear and then reappear several blocks above its original position.

Preserve the original Minecraft block state and textures.

A grass block should still look like a grass block when raised.

Stone should still look like stone.

Sand should still look like sand.

Initially support ordinary earth-related blocks such as:

- Dirt.
- Grass blocks.
- Coarse dirt.
- Rooted dirt.
- Stone.
- Cobblestone.
- Deepslate.
- Sand.
- Red sand.
- Gravel.
- Clay.
- Granite.
- Andesite.
- Diorite.
- Tuff.
- Other compatible ordinary geological blocks.

Use appropriate material tags and configurable compatibility rules where possible.

Do not blindly allow manipulation of every solid block.

Initially exclude:

- Bedrock.
- Containers.
- Block entities.
- Machines.
- Multiblock structures.
- Protected blocks.
- Blocks that cannot safely be detached and restored.

Make removal and magical object creation duplication-safe.

If object creation fails, the original material must not disappear.

---

# 7. Physical movement system

This is one of the most important parts of the entire mod.

Do not implement magical movement through repeated teleportation.

Use continuous-looking, interpolated physical movement.

The simulation should include:

- Acceleration.
- Deceleration.
- Momentum.
- Gravity.
- Velocity limits.
- Angular velocity.
- Damping.
- Mass-dependent movement.
- Collision detection.
- Smooth target following.

A bounded spring-damper movement controller or another suitable physically inspired movement system is acceptable.

The movement should feel intentional and responsive without excessive bouncing or oscillation.

## 7.1 Server and client responsibilities

The server must remain authoritative over physical positions and world modifications.

The client should interpolate between synchronized positions and rotations.

Minecraft normally simulates the world at 20 ticks per second. Magical objects must nevertheless appear smooth at higher rendering frame rates.

Avoid visibly stepping through positions once per server tick.

Test movement at different frame rates and under ordinary server latency where possible.

## 7.2 Weight

Different materials should feel physically different.

Dirt should feel relatively light.

Stone should feel heavier and more deliberate.

Deepslate should feel dense.

Sand and gravel should shed more small particles.

Future metal manipulation should feel especially heavy.

Do not simply assign identical movement behavior to every material.

## 7.3 Movement intensity

Movement modifiers should affect actual physical behavior.

"Gently" should produce:

- Lower acceleration.
- Lower maximum velocity.
- Controlled deceleration.
- Minimal debris.
- Quiet movement sounds.

"Quickly" should produce:

- Faster acceleration.
- Higher movement speed.
- More pronounced movement.

"Violently" should produce:

- Strong acceleration.
- Higher impact potential.
- More debris.
- Stronger physical reactions.

All values should be bounded and configurable.

---

# 8. Sustained levitation

When an object reaches its target position, it should remain suspended until another instruction changes its behavior.

Do not make suspended objects look completely frozen.

Use subtle, natural motion:

- Very slight rotational drift.
- Small positional adjustments.
- Occasional falling dust.
- Gentle correction toward the desired position.

The effect should communicate that a physical object is being actively held against gravity.

Avoid exaggerated bobbing that makes heavy stone look like a balloon.

When the player says:

"Be still."

The object should settle into a more precise stationary hold.

Future magical control attributes should influence how stable levitation appears.

---

# 9. Required physical operations

Implement the following operations through the existing compositional architecture.

## 9.1 RAISE and LOWER

Examples:

- "Raise this stone."
- "Lift this rock three blocks."
- "Raise five stones around me."
- "Lower them gently."
- "Move them five blocks upward."

Support relative vertical displacement.

Preserve contextual references when objects are already controlled.

Raising an already controlled object should move that object rather than create another copy.

## 9.2 MOVE

Examples:

- "Move it forward."
- "Move them five blocks upward."
- "Move this stone to the left."
- "Move it there."
- "Move it above me."

Support recognized directions, distances, world destinations, and player-relative destinations.

Where vocabulary is missing, extend the existing grammar rather than hardcoding complete sentences.

## 9.3 PULL

Examples:

- "Bring it closer."
- "Pull the stone toward me."
- "Bring them to me."

Objects should move toward safe positions near the player.

Do not automatically move them directly inside the player's collision box.

## 9.4 PUSH

Examples:

- "Push it away."
- "Send it forward."
- "Push the stone five blocks."

The object should accelerate in the intended direction.

A controlled push and a released projectile must be distinguishable.

## 9.5 ROTATE

Examples:

- "Rotate it slowly."
- "Spin them."
- "Rotate them faster."
- "Stop rotating."

Rotation should be smooth and independent from positional movement.

Support updating an existing rotation operation.

Do not create duplicate rotation effects every time a player changes the rotation speed.

## 9.6 HOLD

Examples:

- "Hold it here."
- "Hold them above me."
- "Hold them behind me."
- "Hold the stone still."

A fixed world position must remain fixed.

A player-relative position must update as the player moves.

## 9.7 FOLLOW

Examples:

- "Follow me."
- "Let the stones follow me."
- "Keep them behind me."

Controlled objects should follow smoothly without teleporting.

They should maintain safe spacing and avoid constantly colliding with the player.

## 9.8 RELEASE

Examples:

- "Release it."
- "Release them."
- "Release all."

Released objects should stop being magically sustained.

Existing physical matter should retain appropriate momentum and begin falling under gravity.

Temporary created matter should follow its own dissipation rules.

## 9.9 STOP and CONTINUE

Support stopping active movement without necessarily ending magical control.

Where possible, allow the player to resume the previously paused operation.

Clearly define the difference between stopping movement, releasing control, and dispelling created matter.

---

# 10. Selection versus continuous movement

During testing of the previous version, the interpreter represented stones selected "around me" using a follow_caster reference.

Investigate this behavior.

Selecting stones around the player must not automatically mean those stones should continuously follow the player.

For example:

"Raise three stones around me."

Should select three nearby stones and raise them from their existing positions.

It should not automatically cause them to follow the caster when the caster walks away.

By contrast:

"Hold three stones around me."

May establish a continuously updated player-relative arrangement.

And:

"Let these stones follow me."

Should explicitly establish following behavior.

Selection regions, destination positions, and continuously updated spatial relationships must be distinct concepts.

---

# 11. Group manipulation

The previous release successfully recognized groups of three stones.

Now those groups must correspond to actual physical magical objects.

When controlling multiple stones:

- Maintain individual object identities.
- Maintain a shared group reference.
- Allow group movement.
- Allow individual movement.
- Allow group rotation.
- Allow individual rotation.
- Maintain safe spacing.
- Prevent objects from unnecessarily overlapping.

Support group instructions such as:

"Raise three stones around me."

"Rotate them slowly."

"Move them five blocks upward."

"Spread them apart."

"Bring them together."

"Release them."

Where feasible, introduce selection of individual group members:

- "Release one of them."
- "Move the closest one."
- "Raise the largest one."

If these more advanced references are not yet supported, reject them clearly and preserve the architecture needed to implement them later.

---

# 12. Temporary matter creation

Implement basic Earth matter creation.

Examples:

"Create stone."

"Create three stones."

"Create dirt in front of me."

"Create five stones above me."

Creation must not require existing physical ingredients.

Created matter should appear as temporary magical objects.

## 12.1 Creation visuals

Do not make a fully formed block abruptly pop into existence.

For Earth creation, use a visually grounded formation sequence.

The intended appearance is:

1. Small dust and mineral particles gather toward a central location.
2. The material begins forming.
3. Small fragments visually converge.
4. The final block becomes solid and recognizable.
5. The surrounding particles settle or disperse.

This can be achieved through lightweight procedural rendering, particles, scale transitions, and opacity effects where appropriate.

Avoid expensive simulations of hundreds of individually physical fragments.

The result should feel like matter is being assembled through magic.

## 12.2 Temporary matter rules

Unbound created matter must not be obtainable as ordinary permanent Minecraft resources.

Prevent exploits involving:

- Mining.
- Crafting.
- Dropping items.
- Inventory insertion.
- Entity death.
- Disconnecting.
- Chunk unloading.
- Server restarts.

Temporary matter should dissipate when its sustaining conditions end.

Implement a configurable temporary matter lifecycle.

Full mana consumption will be introduced later, but the distinction between temporary and permanent matter must exist now.

---

# 13. Geometry and arrangement

Implement reusable geometry arrangement operations.

Do not implement a separate spell for every structure.

The arrangement system should calculate target positions based on:

- Number of objects.
- Object dimensions.
- Requested geometry.
- Desired orientation.
- Selected destination.
- Available space.
- Existing obstacles.

Initially support:

- Lines.
- Walls.
- Platforms.
- Pillars.
- Rings.
- Basic rectangular arrangements.

Examples:

"Arrange them into a wall."

"Form a line in front of me."

"Arrange the stones into a platform."

"Stack them into a pillar."

"Form a ring around me."

A wall created from three stones should be a small wall.

A wall created from twelve stones should use those twelve stones.

The geometry system must not create additional matter automatically unless a creation instruction explicitly authorizes it.

Objects should move smoothly toward their assigned positions.

They should not teleport into formation.

Where possible, assign positions in a way that minimizes unnecessary crossing and collisions between objects.

---

# 14. Permanent binding

Implement real permanent binding into ordinary Minecraft blocks.

Example:

"Arrange them into a wall and bind them in place."

The stones should first move into their assigned wall positions.

Only after the arrangement is sufficiently complete should binding occur.

This is extremely important.

The word "and" must not cause the BIND operation to execute before the ARRANGE operation has finished when binding depends on the completed arrangement.

Introduce an operation scheduler capable of recognizing dependencies.

## 14.1 Binding animation

The intended sequence:

1. The object approaches its final block position.
2. Its rotation gradually aligns with the Minecraft block grid.
3. Its movement slows.
4. It settles into the intended position.
5. A subtle material-specific particle effect occurs.
6. The magical object converts into an ordinary Minecraft block.
7. The object is removed from active magical control.

The transition should be seamless.

Avoid a visible moment where both the magical object and permanent block coexist.

Avoid visible snapping whenever reasonably possible.

## 14.2 Binding validation

Before binding, verify:

- The target block position is valid.
- The position is within permitted world boundaries.
- The position does not overwrite protected material.
- The position is not occupied by an incompatible block.
- The placement does not trap or intersect entities improperly.
- The caster has appropriate permissions.
- The object has not already been bound.

If placement is invalid, retain control of the object and report the reason.

Do not silently delete the object.

Once successfully bound, created matter becomes permanent ordinary Minecraft matter.

Permanent bound matter must survive death, logout, world saving, and world reloads.

---

# 15. Operation scheduling and interaction

Implement a reusable operation scheduler.

The language interpreter already understands multiple instructions. The physical execution engine must now determine how those instructions interact over time.

## 15.1 Sequential operations

"Raise the stone, then release it."

The release must occur after the raising operation reaches its defined completion condition.

## 15.2 Compatible simultaneous operations

"Raise the stone while rotating it."

The stone should rise and rotate simultaneously.

## 15.3 Dependency-based operations

"Arrange them into a wall and bind them in place."

Binding must wait for arrangement to finish.

## 15.4 Updating existing operations

"Rotate it slowly."

Followed by:

"Rotate it faster."

Should update the existing rotation behavior.

It should not start a conflicting duplicate rotation.

## 15.5 Conflicting operations

If the same object receives incompatible instructions, use deterministic conflict resolution.

A newer direct movement instruction may replace an older movement target.

Compatible rotation may continue.

Do not allow two contradictory movement controllers to fight each other indefinitely.

Future multiplayer magical contests will build on this system, but actual contests between players are not required in this update.

---

# 16. Collision and release behavior

Magical objects should interact with the physical world.

Initially implement simplified, performant collision handling.

Objects should not freely pass through:

- Solid terrain.
- Buildings.
- Other relevant physical obstacles.

Use bounded collision checks and suitable velocity limits.

Where feasible, use swept collision checks for faster objects.

When an existing block is released:

- Preserve appropriate velocity.
- Apply gravity.
- Allow it to fall.
- Resolve collisions.
- Settle into a valid block position where possible.

If ordinary placement is impossible, use a documented safe recovery behavior.

For example, an existing stone may become an ordinary dropped stone item if it cannot safely settle.

Temporary created matter must never use a recovery behavior that grants permanent resources.

## 16.1 Impact damage

Fast-moving physical objects may damage entities on impact.

Damage should depend on:

- Material mass.
- Impact velocity.
- Collision circumstances.

A gently floating stone should not constantly damage nearby entities.

Prevent repeated damage every tick from the same resting collision.

Make damage limits configurable.

Respect relevant game rules and server permissions.

---

# 17. Visual direction

The visual identity of Magic must remain grounded, organic, and physically expressive.

We are not making a generic RPG magic mod.

Avoid:

- Excessive glowing purple particles.
- Huge magical circles for ordinary actions.
- Identical effects for every material.
- Abrupt teleportation.
- Constant explosions.
- Weightless-looking stone.
- Unnecessary visual clutter.
- Flashing effects that obscure the player's vision.

The environment itself should be the main spectacle.

## 17.1 Earth detachment

A stone should appear to loosen before rising.

Use subtle movement, small debris, and material-specific dust.

The original terrain should transition naturally into the detached object.

## 17.2 Earth movement

Stone should feel heavy.

When moving quickly, the object may tilt slightly in the direction of acceleration.

When slowing down, it should smoothly correct its orientation.

When hovering, it should appear deliberately sustained.

## 17.3 Earth rotation

Rotation should be smooth and visually continuous.

Avoid snapping between orientations.

A slowly rotating stone should appear almost sculptural.

## 17.4 Group movement

Multiple stones should move like individually controlled pieces of physical matter.

Avoid making every object move in perfectly synchronized robotic motion.

Small controlled differences in timing and orientation can make group manipulation feel more organic.

These differences must not compromise precision or predictable gameplay.

## 17.5 Binding

Binding should feel like the material is settling into reality.

Use controlled alignment, subtle dust, and an appropriate settling sound.

Do not use a generic magical explosion.

## 17.6 Dissipation

Temporary created earth should break down into small fragments and dust before disappearing.

Do not make it simply vanish unless necessary for emergency cleanup.

Visual effects must remain performant and configurable.

---

# 18. Player casting animations

Introduce the automatic casting animation architecture in this update.

If technically feasible, implement an initial set of visible casting animations.

Do not require separate animations for every possible sentence.

Animations must be selected according to active fundamental magical operations.

## 18.1 Raising animation

The character lifts one hand or both hands upward.

For a small stone:

- One arm may rise gently.
- The body remains relaxed.
- The gesture is controlled and modest.

For multiple heavy stones:

- Both arms may rise.
- The stance becomes stronger.
- The torso communicates physical effort.

The stone's acceleration should correspond visually with the gesture.

## 18.2 Pulling animation

The character extends a hand toward the target and draws the arm inward.

Stronger pulling operations may involve a slight backward weight shift.

## 18.3 Pushing animation

The character extends an arm toward the intended destination.

Stronger pushes may involve a forward weight shift and more forceful extension.

Avoid making every push look like an exaggerated combat attack.

## 18.4 Rotation animation

Use controlled circular arm or hand movements.

Continuous rotation should transition into a subtle sustained gesture.

The character should not endlessly repeat a dramatic attack animation.

## 18.5 Sustaining animation

After the initial movement, the character should transition into a relaxed casting posture.

A sustained object should not require the character to repeatedly raise and lower their arms.

## 18.6 Arrangement animation

The character should appear to guide or position multiple objects.

Possible motions include:

- Moving the hands apart when spreading objects.
- Bringing the hands together when compressing an arrangement.
- Guiding objects toward their destinations.
- Holding a controlled stance while objects settle.

## 18.7 Binding animation

Use a deliberate settling gesture.

The hands may move downward or inward as the material aligns with the block grid.

The gesture should conclude as the material becomes permanent.

## 18.8 Release animation

The character relaxes their arms and returns smoothly to their normal posture.

## 18.9 Animation transitions

Animations must blend between operations.

Example:

Raise → sustain → rotate → move → arrange → bind → relax.

Avoid abrupt transitions between unrelated poses.

Allow ordinary movement while sustaining magic where technically feasible.

Do not unnecessarily lock the player in place.

## 18.10 First-person presentation

First-person casting animations should be visible without obstructing most of the player's screen.

Avoid constant exaggerated hand movements.

## 18.11 Third-person presentation

Third-person animations should communicate the player's intention to observers.

The direction of gestures should correspond with the direction of the magical target or movement.

## 18.12 Animation architecture

Keep animation selection independent from the physical magic engine.

Expose relevant operation states and intensity information to the animation controller.

Future Epic Fight integration must be possible without rewriting physical operations.

Do not make Epic Fight a mandatory dependency in this update.

If full custom animations cannot be implemented reliably yet, prioritize functional physical magic and provide a clean animation interface with honest documentation of what remains unfinished.

Do not introduce broken or visually disruptive animations merely to claim that the feature exists.

---

# 19. Sound design

Add material-appropriate sound feedback.

Earth detachment:

- Dirt shifting.
- Stone scraping.
- Small fragments breaking loose.

Earth movement:

- Subtle material movement sounds.
- Stronger low-frequency rumbling for heavier groups.

Binding:

- A soft, solid settling sound.

Impact:

- Appropriate stone, dirt, gravel, or sand impact sounds.

Temporary matter creation:

- A subtle gathering or granular formation sound.

Use vanilla Minecraft sounds where appropriate during early development.

Do not use unlicensed external sound assets.

Avoid repetitive loud sounds every game tick.

Scale sound intensity according to actual magical movement and material properties.

---

# 20. Minimal interface and debugging

The current debug output is extremely useful, but it fills a large portion of the screen.

Retain detailed debugging behind a toggle.

During normal gameplay, display concise feedback.

Examples:

- "Understood."
- "Three stones raised."
- "Target obstructed."
- "Unable to bind here."
- "Insufficient compatible material."
- "Released."

The detailed debugging mode should show:

- Original instruction.
- Parsed operations.
- Resolved targets.
- Active physical object identifiers.
- Operation scheduling state.
- Current positions.
- Movement targets.
- Velocity.
- Rotation.
- Collision state.
- Binding status.
- Estimated energy.
- Rejection reasons.

Preserve existing commands wherever possible.

Provide commands or testing controls to:

- Enable detailed debugging.
- Disable detailed debugging.
- Inspect active magical objects.
- Inspect current working memory.
- Release all controlled objects.
- Safely cancel active magic.
- Clear temporary created matter.
- Toggle dry-run execution for troubleshooting.

Do not require the player to manually inspect Java source code to diagnose ordinary gameplay problems.

---

# 21. Energy and progression scope

Do not implement the entire advanced energy and progression system yet.

Continue calculating estimated energy costs.

Actual mana consumption may remain disabled during this prototype so physical behavior can be tested freely.

However, design the execution engine so future energy validation can occur before operations begin and while sustained operations continue.

Do not permanently hardcode unlimited energy.

Include configurable safety limits on:

- Number of controlled objects.
- Creation quantity.
- Selection radius.
- Movement distance.
- Movement velocity.
- Operation frequency.
- Maximum simultaneous effects.

Provisional testing limits may be approximately:

- 32 controlled objects per player.
- 16 blocks per individual creation instruction.
- 16-block material selection radius.
- 64-block maximum movement distance.

These are starting values, not permanent gameplay balancing decisions.

Use stricter limits if required for stability.

---

# 22. Persistence and lifecycle safety

Handle the following events safely:

- Player death.
- Player logout.
- Dimension changes.
- Chunk unloading.
- World saving.
- Server shutdown.
- World reload.
- Emergency cancellation.

The established design is:

- Active magic collapses or releases when the caster dies.
- Temporary created matter dissipates.
- Permanently bound matter remains.
- Player affinity persists.

Existing detached world matter must not be accidentally duplicated or permanently lost.

Use appropriate persistent tracking or safe recovery mechanisms.

Do not leave orphaned magical entities indefinitely after their controller disconnects.

Do not force-load unlimited chunks to sustain magical objects.

Test recovery behavior explicitly.

---

# 23. Performance and modpack compatibility

Magic is intended to eventually operate inside large modpacks.

Avoid expensive unrestricted simulations.

Requirements:

- Bounded world scans.
- Bounded collision checks.
- Configurable particle limits.
- Efficient object synchronization.
- Client-side visual interpolation.
- No unnecessary per-tick allocation of large data structures.
- No unbounded object creation.
- No unnecessary chunk loading.
- No client-only class references on dedicated servers.
- No mandatory Epic Fight dependency.
- Compatibility-conscious rendering.

Where possible, preserve original block models and textures so resource packs continue to affect magical objects.

Avoid custom rendering techniques that unnecessarily conflict with shaders.

Do not claim compatibility with Iris, Oculus, Epic Fight, or other rendering and animation mods unless actually tested against appropriate versions.

---

# 24. Required regression tests

The previous language engine successfully passed its standalone automated tests and initial in-game tests.

Preserve those tests.

Add new tests for physical operation scheduling and state management where feasible.

Specifically test:

1. Raising an existing stone does not duplicate it.
2. Raising an already controlled stone moves the same object.
3. Group references resolve to actual physical objects.
4. Updating movement replaces the previous movement target.
5. Rotation can coexist with movement.
6. Selecting nearby objects does not automatically establish following.
7. Fixed positions remain fixed when the caster moves.
8. Relative positions update correctly.
9. Arrangement completes before dependent binding.
10. Binding converts each object exactly once.
11. Invalid binding does not destroy material.
12. Temporary matter cannot become permanent without binding.
13. Released existing matter settles or recovers safely.
14. Death and logout do not create duplication exploits.
15. Unsupported operations fail safely.
16. Existing language tests continue passing.

Test actual Minecraft execution wherever your environment permits.

Clearly distinguish automated tests from real in-game tests.

---

# 25. My in-game acceptance tests

I will personally perform the following tests using the compiled JAR.

## Test A: Basic levitation

Look at a stone block.

`/magic say hear my will`

`/magic say raise this stone`

Expected:

The stone physically detaches, rises smoothly, and remains suspended.

## Test B: Contextual movement

`/magic say move it five blocks upward`

Expected:

The same stone rises another five blocks without duplication.

## Test C: Rotation

`/magic say rotate it slowly`

Expected:

The stone rotates smoothly while suspended.

## Test D: Combined operations

`/magic say raise three stones around me and rotate them slowly`

Expected:

Three real stones rise from their original positions and rotate.

## Test E: Following

`/magic say hold them behind me`

Expected:

The stones move behind the player and maintain the requested relative position as the player moves.

## Test F: Construction

`/magic say arrange them into a wall and bind them in place`

Expected:

The stones smoothly arrange themselves into a wall, align with the block grid, and become permanent ordinary blocks.

## Test G: Creation

`/magic say create five stones`

Expected:

Five temporary magical stone objects appear through a visible formation effect.

## Test H: Permanent created matter

`/magic say arrange them into a platform and bind them in place`

Expected:

The five created stones form a permanent platform.

## Test I: Release

Raise another stone.

`/magic say release it`

Expected:

The stone falls naturally and settles or recovers safely.

## Test J: Affinity restrictions

`/magic say create fire around me`

Expected:

The instruction is rejected because the player currently possesses Earth affinity.

## Test K: Persistence

Create and bind a stone structure.

Save and exit the world.

Reload the world.

Expected:

The permanent structure remains without duplicated magical entities.

## Test L: Emergency cancellation

Activate multiple magical objects.

Use the cancellation mechanism.

Expected:

All affected operations terminate according to their safe lifecycle rules.

---

# 26. Features intentionally postponed

Do not attempt to implement the entire final mod in Update 1.

The following features remain part of the long-term specification but are postponed:

- Offline microphone recognition.
- Additional affinities.
- Randomized multi-affinity assignment.
- Full mana consumption.
- Environmental energy extraction.
- Life-force sacrifice.
- Advanced magical progression.
- Full magical instability and backfires.
- Multiplayer magical contests.
- Water fluid simulation.
- Fire simulation.
- Air simulation.
- Nature growth simulation.
- Advanced material reactions.
- Persistent conditional enchantments.
- Legendary rituals.
- Full Epic Fight animation integration.

Preserve architectural support for these systems.

Do not silently remove them from the long-term development specification.

---

# 27. Build and delivery requirements

The previous source ZIP successfully compiled using my GitHub Actions workflow.

I do not compile the mod locally.

My workflow uploads your source ZIP to GitHub, extracts it, runs Gradle, and produces the downloadable mod JAR.

Maintain compatibility with:

- Java 21.
- Gradle 8.14.3.
- Minecraft 1.21.1.
- NeoForge.
- The existing `languageTest` Gradle task.

Provide a complete source ZIP named:

`magic-0.1.0-source.zip`

The archive must preserve the original project structure with a top-level `magic` directory.

The expected structure is:

    magic/
        build.gradle
        settings.gradle
        gradle.properties
        gradlew
        gradlew.bat
        gradle/
        src/
        README.md
        CHANGELOG.md
        SPECIFICATION.md
        TESTING.md

Include all required Java source files, resources, entity registrations, models, textures, animation assets, metadata, and build configuration.

Do not provide isolated patches that require me to manually merge source files.

Provide a complete replacement project archive.

If your environment can compile the full NeoForge project, also provide the compiled JAR.

If it cannot, state that clearly and provide the complete source ZIP for my GitHub build workflow.

Do not fabricate a successful build.

---

# 28. Final delivery report

When delivering Update 1, provide:

1. Complete source ZIP.
2. Compiled JAR if genuinely available.
3. Detailed changelog.
4. Newly implemented operations.
5. Exact in-game testing commands.
6. Known limitations.
7. Automated test results.
8. Build verification results.
9. Features that remain incomplete.
10. Any changes to the existing language grammar.
11. Any required changes to my GitHub workflow.

Do not describe unfinished systems as fully implemented.

---

# 29. Definition of success

The ultimate success of Update 1 is this experience:

I enter Minecraft and look at a stone.

I type:

"Raise this stone."

The ground loosens.

Dust falls.

The stone physically rises from the earth.

It floats in front of me with subtle movement.

I type:

"Rotate it slowly."

The stone begins rotating smoothly.

I type:

"Raise three more stones."

Additional stones rise.

I guide them through the air using ordinary English instructions.

I arrange them into a wall.

I bind them in place.

The stones smoothly settle into permanent Minecraft blocks.

This experience must emerge from the compositional language engine and reusable physical operations.

There must not be a predefined wall spell, bridge spell, or rock levitation spell.

The player should feel as though they are manipulating the physical world through language and intention.

That is the purpose of Magic.

Begin actual development of Update 1 using the existing Phase 0 project as the foundation.