# Offline speech recognition: evaluation (for 0.1.0)

Status: research done, **not yet integrated or tested**. Items marked *(verify)* must be confirmed during 0.1.0.

## Recommendation: Vosk, with grammar-constrained recognition

| | Vosk | whisper.cpp | Picovoice (Cheetah/Rhino) |
|---|---|---|---|
| Licence | Apache 2.0 (library and small English model) | MIT | Commercial; needs an access key |
| Offline | Yes | Yes | Yes, but requires an AccessKey account |
| Streaming / low latency | Yes, partial and final results | No (chunked; slower) | Yes |
| Java binding | `com.alphacephei:vosk` 0.3.45 on Maven Central (JNA) | None official; would need our own JNI | Official |
| Model size | ~40–50 MB small English model | ~75 MB+ (tiny/base), better accuracy | small |
| Restricted vocabulary | **Yes: runtime grammar (word list)** | Prompting only | Rhino: intent grammar |
| Fits spec "no subscription/API key" | Yes | Yes | **No** |

**Why Vosk:** streaming results (needed for live subtitles and long rituals), a Java binding, a permissive licence,
and above all *runtime grammars*. We can pass the recogniser exactly the words in `en_us.vocab` plus `[unk]`. That
should sharply improve accuracy for magic words, and anything outside the vocabulary comes back as `[unk]`, which
the parser already rejects safely.

Planned two-recogniser design:
1. **Dormant:** grammar = the awakening phrase(s) + `[unk]`. Ordinary conversation produces `[unk]` → ignored.
   This is the strongest guarantee for acceptance test 5 ("ordinary conversation while dormant does not cast").
2. **Listening:** grammar = the full vocabulary + `[unk]`, regenerated automatically from the lexicon.

whisper.cpp stays an option for a future high-accuracy mode (better on accents), probably as an optional add-on.

## Packaging plan
- Add `com.alphacephei:vosk` with NeoForge **jarJar** so players need no separate install.
- Native libraries: the Vosk Java artifact is expected to contain natives for Windows x64, Linux x64 and macOS
  *(verify which platforms; Apple Silicon support needs checking)*.
- **JNA:** Minecraft already ships JNA. Use the game's copy rather than bundling a second one *(verify version compatibility)*.
- **Model:** bundle the small English model (~40–50 MB) so no download is ever needed. Alternative if JAR size is a
  problem: a separate `magic-voice-model` JAR dropped in the mods folder. A first-run internet download is avoided,
  because the spec forbids needing internet during gameplay.

## Audio capture
- `javax.sound.sampled`: enumerate `AudioSystem.getMixerInfo()`, open a `TargetDataLine` at 16 kHz mono 16-bit.
- A dedicated daemon thread feeds audio to the recogniser. Never the render or server thread.
- Raw audio is never stored or sent. Only final recognised text (plus confidence) goes to the server as a
  structured request.
- Release the line and the recogniser on world exit and game shutdown.
- macOS: the launcher needs microphone permission the first time *(document in install guide)*.

## Risks
- Native library load failures on unusual platforms: voice must fail gracefully, leaving the text interface working.
- Accuracy with background noise: sensitivity/gain setting and the confidence threshold (already configurable).
