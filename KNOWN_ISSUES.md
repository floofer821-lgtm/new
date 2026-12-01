# Known issues & limitations — 0.1.0 "Manifestation"

## Build & verification
- **Not compiled in the development environment.** It has no access to NeoForge, Maven Central or Mojang. Your
  GitHub Actions workflow builds the JAR. The first real compile may surface small API mismatches. Paste the
  error and it will be fixed.
- The Minecraft-facing code (`mc/`, about 1,450 lines) was type-checked only against hand-written stand-ins
  for the ~100 Minecraft/NeoForge classes it uses. That catches mistakes in our own code, not wrong
  assumptions about Minecraft's API.
- **Nothing has been tested in-game by the developer.** All physical behaviour was verified in an automated
  block-world simulation that runs the real engine code tick by tick (see CHANGELOG, "Automated tests").
  Rendering, networking, interpolation, particles, sounds and persistence exist only in Minecraft and are untested.

## Not implemented yet (by plan)
- Voice recognition (offline Vosk is planned; see docs/SPEECH_RECOGNITION_EVALUATION.md).
- **Visible casting animations.** The selection architecture is done and tested: the server picks a pose from
  active operations (raise one/two hands, pull, push, rotate, shape, bind, sustain, release, strain) with intensity
  and aim direction; `/magic objects` shows it. Drawing it on the player model needs a client model hook (mixin) or
  an Epic Fight module. Per spec §18.12 that waits until it can be done reliably, rather than shipping broken poses.
- Mana is estimated but never consumed. The energy check runs through a replaceable policy that currently allows everything.
- Operations understood but not physical yet: shatter, break, fracture, divide, compress, expand, flatten, stretch,
  shape, disperse, heat, cool, freeze, melt, transform, grow, bloom, regenerate, contain, redirect, draw, transfer,
  destroy, dissolve, extinguish. Instructions containing any of them are refused whole; nothing happens.
- "until" conditions are refused for physical execution (they still parse).
- Spheres and domes are refused as arrangements; lines, walls, platforms, pillars, rings and cubes work.

## Behaviour to be aware of
- **Bridges rest on the water surface:** "lower them gently" over water stops at the surface, so the deck ends
  up flush with the banks rather than in the water.
- Sand and gravel that are *bound* in mid-air fall afterwards, exactly like vanilla sand and gravel.
- A stone that can't settle (e.g. it lands inside a mob) drops its normal loot, as if mined: stone → cobblestone,
  grass block → dirt. Created matter never drops anything.
- Saved worlds: real (detached) stones in flight are saved and settle back into the world when the chunk loads again.
  Created stones are never saved, so they are simply gone after a restart.
- Players can't stand on floating stones yet (they aren't solid to entities). Bind them first.
- Impact damage only applies when objects move fast (≥ 6 blocks/s). It never hits the caster, and respects server PvP settings.
- Claim/protection mods: detaching fires the standard block-break event, so claims can block it. Binding checks
  spawn protection and build permission but doesn't fire a place event yet, so some claim mods may not block binding.
- Portals: a magical object pushed into a nether portal is untested.
- Creation particles approximate "gathering" with block-fragment particles aimed inward. Minecraft randomises their
  direction somewhat, so it reads as swirling dust converging rather than precise inward streams.
- A one-frame flicker is possible when a block detaches (the block removal and the entity spawn arrive in the same tick).

## Compatibility claims
Epic Fight, Iris/Oculus and shader packs are **untested**. Magical objects render through the vanilla block renderer
(no custom shaders or render types), which is the most compatible approach, but no compatibility is claimed.
Multiplayer works by design (server-authoritative, per-player state) but is untested. Another mage's objects are
refused ("held by another mage's magic"); contests are a future feature.

## Language (unchanged from 0.0.1 unless noted)
- Any unknown word rejects the whole instruction (deliberately strict).
- "and" joining nouns ("the stone and the dirt") is not supported.
- Conditionals (if / when / unless / except / without) are recognised and refused.
