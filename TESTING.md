# What to test — 0.1.0 "Manifestation"

Use a **creative or survival test world** you don't mind changing. Stand on fairly flat ground with some
stone/dirt nearby. Every command below works with `/magic say …` after awakening, or `/magic cast …` directly.

Normal feedback is one short grey line (e.g. "Understood." then "Three stones raised." when they arrive).
For the full trace (parse, targets, scheduler, positions) run `/magic debug`. Copy those lines into bug reports.
`/magic objects` and `/magic tasks` show live state at any time.

## Your acceptance tests (Update 1 §25)

| Test | Commands | Expected |
|---|---|---|
| **A** Basic levitation | look at a stone block · `/magic say hear my will` · `/magic say raise this stone` | it trembles briefly, dust falls, it rises ~1 block smoothly and hovers with faint drift |
| **B** Contextual movement | `/magic say move it five blocks upward` | the *same* stone rises 5 more; `/magic objects` still shows **1** object |
| **C** Rotation | `/magic say rotate it slowly` | smooth spin while hovering; then try `rotate it faster`, `stop rotating`, `continue rotating` |
| **D** Combined | `/magic say raise three stones around me and rotate them slowly` | three real stones lift from where they were and rotate |
| **E** Following | `/magic say hold them behind me` → walk around | they settle behind you and keep that position as you move |
| **F** Construction | `/magic say arrange them into a wall and bind them in place` | they glide into a 3-wide wall, stop spinning, align, settle, and become normal blocks — **binding starts only after arranging finishes** |
| **G** Creation | `/magic say create five stones` | fragments gather and five stones grow in front of you |
| **H** Permanent created matter | `/magic say arrange them into a platform and bind them in place` | a flat 5-block platform of ordinary stone |
| **I** Release | raise another stone · `/magic say release it` | it falls, lands, slides into its block cell and becomes a block again |
| **J** Affinity | `/magic say create fire around me` | refused: Earth magic can't affect fire |
| **K** Persistence | build & bind something · Save and Quit · reload | the structure is there; `/magic objects` shows 0 |
| **L** Emergency cancel | hold several objects · `/magic cancel` | all operations stop; real stones are lowered and set back as blocks; created stones crumble |

## Additional things worth trying

**Movement & places**
- `move it forward` · `move this stone to the left` · `move it there` (look somewhere) · `move it above me`
- `bring it closer` · `push it away` · `push the stone five blocks` · `bring them to me`
- `hold it here` then walk away (stays) vs `hold it above me` then walk away (follows)
- `move it where I look` then look around
- `follow me` · `let the stones follow me` · `keep them behind me`
- `lower them gently` over water — they rest on the surface (the creek bridge!)

**Manner** — compare `gently raise this stone five blocks` with `quickly raise this stone five blocks` and `violently push it away`.
Dirt should feel lighter than stone; deepslate heavier.

**Groups**
- `raise this stone` then `raise three more stones` → four in the group
- `spread them apart` · `bring them together` · `release one of them` · `move the closest one forward` · `raise the farthest one`
- `stack them into a pillar` · `form a ring around me` · `arrange them into a line`

**Safety (please try to break these)**
- `raise this chest`, bedrock, a slab → refused with a reason
- bind where a mob or you are standing → "Unable to bind here: something is in the way", objects stay held
- create stones, then log out / die / walk 70+ blocks away → created stones crumble, nothing drops
- raise real stones, then die → they fall and land as blocks; no duplicates in your inventory or the world
- `shatter this stone` → understood but refused ("can't do that physically yet"), nothing moves
- `/magic dryrun` → instructions are understood and resolved but nothing moves (toggle back with `/magic dryrun`)

**Feel & visuals** (subjective — tell me what feels wrong)
- Does the rise look like the ground releasing the stone, or like it pops out?
- Is the hover drift too much / too little? Does heavy stone ever look like a balloon?
- Is motion smooth at your frame rate? Any stutter, rubber-banding or jitter at the end of a move?
- Does binding look like settling, or does anything snap?

## What is NOT in this release
Voice input, visible casting animations (the selection system exists — see `/magic objects` "Pose"), mana use,
other affinities, shatter/compress/divide and other non-movement operations. See `docs/KNOWN_ISSUES.md`.
