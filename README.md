# Magic — voice-powered compositional magic for Minecraft

Minecraft Java 1.21.1 · NeoForge 21.1.x · Java 21 · mod id `magic` · **version 0.1.0 "Manifestation"**

Speak (for now, type) ordinary English to shape the world. Magic is **not** a list of spells. Words map to
fundamental operations, materials, quantities, places and manners. The engine composes them into instructions,
and a physical engine carries them out: real stones loosen from the ground, glide, rotate, gather into walls and
settle into permanent blocks.

## Build status
- The pure-Java engine (language, physics, scheduler, binding rules) was compiled and passes **225 automated tests**.
- The full mod was **not** compiled in the development environment (no access to NeoForge/Mojang servers).
  Your GitHub Actions workflow builds it, unchanged from 0.0.1. If the build fails, paste the error back.

## Getting the JAR
Upload this folder's contents to your GitHub repository as before. The **Build Magic** workflow runs
`languageTest` and then `build`, and uploads **magic-jar**. The mod is `magic-0.1.0.jar`.

(Alternatively, with a Java 21 JDK installed: `gradlew build`. The JAR lands in `build/libs/`.)

## Installing
1. NeoForge for Minecraft 1.21.1 (21.1.x).
2. Put `magic-0.1.0.jar` in `.minecraft/mods/`. No other mods are required.

## Playing
Look at some stone and type:
```
/magic say hear my will
/magic say raise this stone
/magic say rotate it slowly
/magic say raise three more stones
/magic say arrange them into a wall and bind them in place
```
See **TESTING.md** for the full test list and **docs/KNOWN_ISSUES.md** for what isn't there yet.

| Command | |
|---|---|
| `/magic say <text>` | as if spoken (needs "hear my will" first) |
| `/magic cast <text>` | straight to the interpreter |
| `/magic parse <text>` | how a sentence is understood (no world access) |
| `/magic objects` · `/magic tasks` · `/magic memory` | live objects · scheduler · what "it"/"them" mean |
| `/magic release` · `/magic cancel` · `/magic clear` | release all · emergency stop · crumble created matter |
| `/magic debug` · `/magic dryrun` | detailed output · understand-only mode |

## Project layout
```
src/main/java/dev/magicmod/magic/
  core/                ← pure Java, no Minecraft imports, fully unit-tested
    language/          vocabulary, tokenizer, parser, instruction tree, canonicaliser, operation registry
    resolve/           working memory, world view, target & reference resolution, limits
    affinity/          affinities, assignment, permission/material/conflict validation
    session/           listening state machine
    engine/            interpreter pipeline, cost estimate, executors, cast reports
    physics/           magical bodies, spring-damper motion, collision, geometry planner
    execution/         operation scheduler, physical operations, material-conservation lifecycle
    animation/         casting-pose selection from active operations
  mc/                  ← NeoForge glue: entity, world adapter, commands, config, events
  mc/client/           ← client-only rendering
src/main/resources/
  magic/language/en_us.vocab          the vocabulary (add words here)
  data/magic/tags/block/…             which blocks count as stone/earth/sand/gravel/clay, and which are immovable
src/test/java/…                       LanguageSelfTest + PhysicsSelfTest — `./gradlew languageTest`
SPECIFICATION.md                      the full creative/technical spec, including Update 1
CHANGELOG.md · TESTING.md · docs/     history · test plan · decisions, known issues, speech evaluation
```
