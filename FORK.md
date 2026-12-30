# Fork notes

This is a fork of [kaisoapbox/kaiboard](https://github.com/kaisoapbox/kaiboard) (BSD 3-Clause,
copyright 2024 kaisoapbox), started from upstream commit `0a75d47`. The fork's changes are listed
here against that commit. Whisper stays the speech engine and `ggml-tiny.en` stays the default
model; nothing here adds a second engine.

The app is `io.github.comm0n_s3nse.jargon`; the debug build installs as `io.github.comm0n_s3nse.jargon.debug` and is labeled "Jargon (debug)", so
it can sit next to the Play or F-Droid app.

## Bugs fixed in upstream code

- **Native build broken against its own pinned whisper.cpp.** `lib/src/main/jni/whisper/CMakeLists.txt`
  looked for whisper.cpp one directory too high, and listed ggml sources the pinned commit no
  longer has (`ggml-backend.c` is now `.cpp`; `ggml-cpu.c` and `ggml-aarch64.c` were added).
- **Debug builds ran whisper unoptimized.** `-O3` was only applied to non-debug builds. Whisper
  at `-O0` took 5-10 s for a sentence that takes under a second optimized.
- **The recorder outlived its screen.** `MainScreenViewModel.onCleared()` and the keyboard
  service's `onDestroy()` never stopped the `AudioRecorder` thread, so a swiped-away test screen
  kept recording at full CPU indefinitely.
- **A deadlock closing the settings screen.** `MainScreenViewModel.onCleared()` ran `runBlocking` on
  the main thread and, inside it, called `stopPlayback()`, which needs the main thread to run. The
  main thread waited for itself, the screen froze, and Android reported "not responding" after
  five seconds. It happened whenever the settings screen closed while the keyboard kept the app
  alive. Cleanup there, and in the keyboard service's `onDestroy()`, no longer waits.
- **Quadratic recording buffer.** `Recorder` kept samples in a boxed `MutableList<Short>` and
  copied the whole list on every read. It now uses a growable `ShortArray` and hands the
  transcription callback a copy at most four times a second.

- **Upward drags on the keys never armed on some phones** (1.3): the system clamps a touch to the keyboard
  window's own bounds, so with a window exactly the strip's height a finger that slid up off the mic or
  enter key froze at the top edge after a few pixels, and hold-cancel and the enter flick did nothing
  (traced on a Motorola on Android 14; other phones gave the window more room). The window now carries
  clear, untouchable headroom above the strip, handed back to apps in `onComputeInsets`, so the drags
  are tracked. The same build makes the window background explicitly transparent: that Android painted
  it grey by default, a band around the keys. Debug trace of the two gestures:
  `adb shell setprop log.tag.Gesture DEBUG; adb logcat -s Gesture`.

## Behavior changes

- **Text appears only after the checkmark.** The live preview (composing text on partial audio)
  is gone, along with the background transcription passes. It caused duplicated phrases and a
  wrong cursor in some editors, and made the final pass wait behind a preview pass.
- **Dictation is one commit,** with its leading and trailing space inside the committed string.
- **Spacing follows the cursor:** a leading space only after a letter, digit or `. , ; : ! ? ) ] }`;
  no trailing space before whitespace or closing punctuation; none at all in email fields.
- **Sentence-aware capitalization:** capital only at the start of a field, after a newline, or
  after `. ! ?`; otherwise the first letter is lowercased ("I", "I'm" and acronyms keep theirs).
  Skipped in email, URI and password fields, and in Casual mode.
- **Highlighted text is replaced** with no added spaces, and the model's closing period is dropped
  when the highlight does not end a sentence.
- **Backspace:** deletes by code point or the selection. Hold: characters, then whole words.
  Enter runs the field's editor action (send, search, go, done, next) or inserts a newline.
- **Undo by dragging backspace left.** A small stack (3) of dictations and runs of deletions, each
  valid only while the text around the cursor is unchanged. Nothing is recorded in password or
  email fields.
- **Press-to-talk on the mic,** gated at 240 ms: a tap toggles as before; holding records until
  release; dragging up about 1 cm while holding discards the recording. A ring grows from the
  thumb to show the gate, then a thick hollow outline shows hold mode.
- **Silence trimming:** leading and trailing silence is removed before whisper runs, and a
  recording with no speech in it is not transcribed at all.
- **Keyboard-switch key removed** from the strip (the system's own switch key remains).
- **Sizes in millimeters:** button height and the dead space under the row follow the phone's
  physical DPI, so Android's "display size" setting cannot shrink the keyboard into the nav bar.

- **Thread auto-tune:** the keyboard times a few thread counts on first use and keeps the fastest
  (8 threads measured up to 3x slower than 6 on one phone). The mic button shows progress, settings
  shows the result, and "Auto" re-tunes. A value you set by hand always wins.
- **Choose the speech model and language.** Settings lists the bundled model plus any whisper.cpp
  `.bin` the user adds from the file picker (checked by its header, copied into the app, kept
  out of backups). One model is in memory at a time; a model that will not load falls back to
  the bundled one. The language can be set or auto-detected, and English-only models always get
  English. Behind this is a small `SpeechEngine` interface so other engines can be added.
- **A second engine: parakeet.cpp.** GGUF models such as Fluid Speech Mini run through a
  `:parakeet` module (JNI over parakeet.cpp's C API) behind the same `SpeechEngine` interface.
  The model picker accepts either a whisper `.bin` or a parakeet `.gguf`, and a phone without the
  needed CPU instructions is told so instead of crashing. Both engines load in one process.
- **Tuner uses only the fast cores.** The efficiency cores of a big.LITTLE chip made 6 to 8
  threads run 5 to 50 times slower than 4 on one phone, so the tuner counts only cores near the
  fastest one's speed, treats anything within 10% of the best as a tie (fewest threads wins),
  and, if a tune is ever interrupted, uses a safe default instead of retrying.
  Each model kept its own tuned value until 1.3; see the next item.
- **One tune per phone, on the welcome screen (1.3).** Whisper Tiny, Parakeet Redux and Cohere Nano
  timed at 2 to 8 threads on the ThinkPhone all peaked on exactly the fast cores and all slowed 2 to
  5 times the moment an efficiency core joined, so the thread count is the phone's, not the model's.
  The welcome screen now sizes the phone up while you watch: a small JNI call times a speech-sized
  8-bit matrix multiply (no model needed, so it works before any download) through the same picker,
  a wheel shows the thread count under test and a bar lands per count, longer is faster. The result
  covers every model; per-model values from older builds are still read when the phone has none.
  The welcome shows once per install now, bundled model or not, so it can do this for everyone.
  Caught on the 1.3 upgrade test: the first launch after an install shares the cores with Android's
  optimizing of the app, and that one busy moment picked 6 threads on a phone whose real answer is 4.
  So the decision is made among the fast cores only (the efficiency cores were a 2 to 5x cliff on
  every model measured), each count is timed twice and the better pass counts, and a saved count
  above the fast cores is treated as no tune.
- **Copy trimmed after Will's review of 1.3 (2026-12-25).** The settings page is titled Jargon with one
  line under it saying what it is; the Keyboard section's intro is one line; the Interpreter's is
  Will's own sentence alone; Downloads is its own section whose row reads "5 files, 3.7 GB" over
  "Manage". A debug copy opens on the welcome every launch (Continue is the skip; `--ez welcome
  false` turns it off for a launch). A capital letter landing mid-sentence after a tap into the
  text: the keyboard decides the case from the text before the cursor, and some editors answer ""
  for text they hold; the answer is now checked against the extracted text and the editor's last
  selection update, so an empty answer with the cursor past the start no longer means a sentence.
- **Last touches from the same review:** air under the title line; the Interpreter card's line is
  "English ⇄ Japanese · Inline · Face-to-face" with a little less padding; "Nothing heard" stays
  1.2 s instead of 3.2; "smily face" and "smilie face" make the emoji too, as the models spell it.
- **Six more language pairs (1.4).** English with Portuguese, Spanish, French, German and Italian:
  Cohere Nano hears both sides; English with Slovene: Parakeet Redux hears. Hy-MT3 1.8B, Tencent's
  small translation model (Apache 2.0, 102 languages, 1.35 GB), writes the other side: in the pass of
  2026-12-26 (kaiboard-out/bench/translator-pass-2026-12-26) it was level with Qwen3 4B on 40
  Portuguese travel sentences, 36 right each, in a fifth of the time and half the memory, so Qwen3 4B
  stays only as a translator to pick by hand. Through the Interpreter on the ThinkPhone: heard in 0.7
  to 2.2 s, translated in 2.0 to 3.6 s, 2.25 GB peak. Every one of these is two Latin-script languages, which the script
  cannot tell apart as it does Japanese from English, and neither Cohere Nano nor Parakeet says which
  language it heard: in Cohere's prompt the language is an input token, never an output, so there is
  nothing to read. The words decide instead (`LanguageGuess`: each language's commonest short words
  and its telling letters; a pair has only two candidates), with the keyboard's 27 MB audio detector
  loaded as a fallback for a word or two when it is installed. No set requires the detector. One set
  per pair, named for its translator. Settings shows the pairs in use and one
  "Add a language pair" row for the rest; the Interpreter card's pair line is a menu once more than one
  pair is complete; the keyboard's drawer names whichever pair the Interpreter has.
- **Tutorial leftovers (1.4).** A step for the twin-arrow key when a set is installed (open the drawer,
  close it), the tutorial waits at the bottom of the page once done, "Essential Setup" is "Setup", and
  the title has air around it.
- **Updates without the browser (1.4).** About's update row now does the whole thing: it asks GitHub
  for the newest release (as before, only when asked or when the switch is on), downloads the right
  APK for this copy (with the model inside, or the no-model one) through Android's download manager,
  checks the file against the SHA-256 GitHub publishes for it and against this copy's own package and
  signing key, and opens the system installer on it; Android asks once to let Jargon install updates.
  What goes is the browser, the Downloads folder and the hunt for the right file; the installer's
  confirmation and Android's own scan remain. The install goes through the install action, which only
  the package installer answers (a plain view of an APK brought up a chooser with Termux on the test
  phone). An F-Droid copy keeps its row as a check and a link to the notes. Walked end to end on the
  test phone from a debug copy pretending to be 1.2: 54 MB in under ten seconds, checksum right,
  permission page, installer sheet, "App installed", 1.3 running. Will's follow-up: the model packed
  inside the app now moves to the model folder on first run (`ModelStore.unpackBundled`), where it
  keeps its built-in standing beside the downloaded models, so from 1.4 on every update is the 15 MB
  no-model APK for everyone; only a 1.3 copy's one step to 1.4 still takes the 54 MB file, since 1.3
  never unpacked and would otherwise lose Whisper Tiny.
- **A fifth engine: Kirinki (1.4).** Feanor Labs' Kirinki-Global is Cohere Transcribe 2.0 Nano
  distilled with quantization-aware training into a 139 MB `.kbin`, and on our street clips it is a
  point behind Nano in English, level in Portuguese and a touch ahead in Japanese, from a quarter of
  the memory at twice the speed (kaiboard-out/bench/ears-pass-2026-12-24/README.md). It runs only in
  its own C++20/NEON runtime, so that runtime is the fifth engine: `kirinki-sdk` (their repository,
  Apache 2.0) built as a static library behind a JNI layer in the `kirinki` module, like the other four.
  Its Android build compiles for plain armv8-a and relies on function attributes for the half-precision
  kernels, which NDK 25's compiler does not honour, so the module raises the baseline to fp16 and
  dot-product, which every phone that runs the GGUF engines has (the same check gates both). The
  download is a zip around the file, so the downloader learned to look inside one. Kirinki takes no
  vocabulary; fillers are kept (its verbatim mode), as elsewhere. Through the app's own engine it
  runs at the command-line tool's speed (0.75 to 0.9 s per 13 s clip, 4 threads) with a 513 MB
  fresh-process peak against Nano's 830. A Light English ⇄ Japanese set (Kirinki + PLaMo 0.8B)
  measured 1.15 GB peak against the Mid set's 1.44, hearing Japanese in 0.4 to 0.9 s and English in
  0.8 to 0.9 s; it is the steer for phones of 4 and 5 GB. With those numbers in front of him Will
  made Kirinki Global the Recommended speech model below 6 GB (Cohere Nano stays the pick from 6 GB);
  Parakeet Redux keeps its row for the 25 European languages, Slovene among them.
- **Notices stay as long as they take to read (1.4).** 0.8 s plus 40 ms a character, between 1.2 and
  3.5 s, in the keyboard and the Interpreter alike: "Nothing heard" 1.3 s, "Nothing recognized, try
  again" 2 s, the longer ones about three. Will found the fixed 3.2 s uncomfortable.
- **Recommended knows the chip.** The GGUF engines are built for the 8-bit dot-product instructions
  (`asimddp`, in cores from about 2018 on; budget phones caught up around 2020), and the app already
  reads the kernel's feature list once to refuse those models on a chip without them. The same read
  now feeds the recommendation: on such a chip no GGUF model carries the label, Whisper Tiny does, and
  the welcome's phone card says why. Reading the list is one small file: about 2 ms on the test phone, once per launch.
- **Recommended models you can download.** Settings lists four, each with a plain name, its memory
  use and what it is good for: Whisper Tiny (built in), Fluid Speech Mini, Whisper Small, and
  Canary 1B (shown as coming soon: it needs an engine the app does not have yet). Tapping Download
  shows a screen with the size, memory use, source and the credit its license asks for. The
  download runs in Android's download manager and is checked against a SHA-256 pinned in the app
  (`models/Catalog.kt`) before it is used. This is the app's only use of the network, adds the
  `INTERNET` permission, and happens only after that tap.
- **A third engine: transcribe.cpp** (MIT, pinned at v0.6.0 since 1.3; v0.4.0 before), in a `:transcribe` module. It runs
  the model families that neither whisper.cpp nor parakeet.cpp can, starting with **Canary**, which
  also translates speech into other languages. A "Translate to" setting appears when the active
  model can. **Which engine runs a model** is decided from the file: a `.bin` is whisper.cpp's; a
  `.gguf` with a `parakeet.arch` key in its header is parakeet.cpp's (Fluid); any other `.gguf` goes
  to transcribe.cpp. (`models/GgufInfo.kt` reads only the header, a few kilobytes, so classifying a
  735 MB file is instant. transcribe.cpp's own Parakeet files also say `general.architecture =
  parakeet`, which is why that field alone is not enough.) All three engines load side by side in
  one process, each with its own statically linked ggml.
- **A smaller built-in model.** Whisper tiny.en is bundled as 8-bit `q8_0`: 44 MB instead of 78,
  about a fifth faster and 30 MB lighter in memory, with the same output on test speech.
- **Long dictation is transcribed in pieces while you talk** (1.1). The recorder feeds a
  `Chunker` that cuts at a 600 ms pause once a piece holds three seconds, or at the quietest
  moment near 20 s; each piece is transcribed in the background and only the tail is left when
  you stop. The texts are joined and committed once, through the same pipeline. Measured with a
  real 70 s dictation on a OnePlus 15: Whisper Tiny's wait after the stop fell from about 4 s to
  0.3 s; Canary 180M Flash finished a 12.6 s tail in 0.5 s.
- **Spoken punctuation and emoji** (1.1): "question mark", "period", "comma", "hyphen", "new
  line", "dot dot dot" at the edges (hyphen, ellipsis and new line also mid-sentence), and some
  thirty emoji phrases. Both are Behavior switches with the lists a tap away. Chat shorthand
  (lol, imo, tbh…) stays lowercase.
- **Gesture tutorial** (1.1): a black page in Essential Setup that walks the seven gestures by
  having you do them; the keys report each one. Always shown in a debug build.
- **Update check** (1.1): on demand in About, or whenever settings open if switched on in
  Behavior; it asks GitHub for the newest release and links to its page. The keyboard process never uses the network.
- **Speech model and Translation model** sections (1.1), five recommended models: Whisper Tiny,
  Fluid Speech Mini, Canary 180M Flash (recommended); Whisper Small, Canary 1B. The language rows
  offer every language a model's file lists, named by the system (Canary 1B's 25, Slovenian
  included), not just the short list. Moonshine Tiny was
  tried and dropped: once dictation is transcribed in pieces its speed no longer bought anything, and
  its text was the roughest of the three; transcribe.cpp still runs it through "Add a model file".
- **Vocabulary** (1.2): names and terms the models should know, one per line in Behavior; passed to
  Whisper as its prompt and to the transcribe.cpp models that take a word list (Canary does not).
- **"I speak: Auto" for Canary** (1.2): a 27 MB language detector (VoxLingua107 ECAPA, through
  transcribe.cpp) is offered when Auto is chosen for a translating model and decides once per
  recording, among the languages the model knows. Only a sure read of at least 1.5 s of speech
  locks the recording; a doubtful one is English for that piece and the next piece gets another look.
- **Spoken phrases per language** (1.2): Portuguese and Slovenian have their own emoji and
  punctuation phrases, active only while that language is the one spoken, so one language's sounds
  never trigger another's emoji; the English phrases work everywhere. Drafted from dictionaries,
  corrections welcome. Emoji always stand apart from the word before them.
- **Undo and redo** (1.2): the stack holds eight edits; a drag left takes out the last dictation
  even after backspaces (what you typed over it is put back), a drag right redoes it.
- **Numbers as digits** (1.2): "forty ninety" → 4090, "nineteen eighty four" → 1984, "three point
  one four" → 3.14; a number word on its own below ten stays a word. A Behavior switch.
- **Double-tap on the mic** (1.2) says, in the language you speak, that the offline agent is coming.
- **Japanese** (1.2.1): kana and kanji take no spaces around them or between pieces; 。！？ end
  sentences; まる, てん, はてな, びっくりマーク, なかぐろ and 改行 are spoken marks (the hiragana まる and
  てん only after a sentence-final syllable, since they also end verbs), and 〜の絵文字 names an emoji.
  Drafted without a native speaker, corrections welcome.
- **Parakeet 0.6B Japanese** (1.2.1) in the catalog: NVIDIA's Japanese hybrid TDT-CTC model, through
  parakeet.cpp, 927 MB at Q8_0, about 950 MB of memory. On a OnePlus 15 the CLI loaded it in 0.8 s and
  wrote a 6.8 s sentence in 0.9 s more at 4 threads (8 threads were twice as slow). A model whose file or
  catalog entry lists one language is always asked for that language, whatever "I speak" says, so the
  Japanese phrases and text rules follow the model.
- **A translator** (1.3): a fourth engine, llama.cpp, runs a text language model (Qwen3 4B Instruct,
  2.5 GB) that translates what any speech model heard, so "Write in" works for every model and
  every language, not only Canary's. A speech model's own translation was not good enough: Granite
  Speech turned "crab" into turnip in an allergy question, and Whisper can only write English. Qwen3
  4B got all seven test sentences right in both directions on a OnePlus 15, about 4 s each. Spoken
  marks are applied in the language heard before translating; the translation is typed as written
  and shown large on the strip until tapped. "English \u21c4 Japanese" writes whichever language is
  heard as the other, decided by the detector or, failing that, by the script of the text; it is also
  on the mic's left slide as EN\u21c4JA. The translator loads only while "Write in" wants it.
- **Two sets of ears for a pair** (1.3): when the speech model hears only one side of "English \u21c4
  Japanese" (Parakeet Japanese, or Whisper Tiny), the most specialised installed model that hears the
  other side is loaded beside it, and the language detector sends each piece to the right one, sure
  after a second of speech. Parakeet Japanese plus Whisper Tiny hear a sentence in under a second
  with 1.2 GB between them, against Granite's 3 s and 3.3 GB; the translation still takes about 4 s.
- **PLaMo 3 Translate** (1.3) as the translator for Japanese: Preferred Networks' models made for
  Japanese \u21c4 English, in two sizes, 2B (1.7 GB) and 0.8B (548 MB). In a 40-sentence spoken travel
  test on a ThinkPhone (2022) the 2B got every sentence right at 1.0 s each and 1.93 GB; the 0.8B 39 of
  40 at 0.33 s and 0.67 GB; Qwen3 4B, the general model, about 31 at 5.2 s
  (`kaiboard-out/bench/translator-bakeoff-2026-12-22/`). The app writes PLaMo's own tagged prompt
  (llama.cpp's template function does not know it), asks for the polite form in Japanese and strips the
  tags from the reply. The files are downloaded from Preferred Networks under the PLaMo Community
  License, free for personal use, never bundled. Qwen3 4B stays as the any-language fallback. Spoken
  emoji are not applied to text that is about to be translated.
- **Cohere Transcribe 2.0 Nano** (1.3) in the catalog, and transcribe.cpp moved from v0.4.0 to v0.6.0
  to run it: a 456M-parameter model (528 MB at Q8_0, Apache 2.0) that hears 14 languages, English and
  Japanese among them, and tells them apart by itself. In the Japanese ears bake-off (120 subtitle-cut
  clips of Tokyo and Hokkaido street interviews, `kaiboard-out/bench/ears-bakeoff-2026-12-22/`) its
  character error rate against the captions was 23.8% Tokyo / 37.2% Hokkaido, and against the models'
  consensus 7.5% / 22.7%: better than Parakeet Japanese (27.5 / 43.3, 9.6 / 20.0) and close to Haas-ja
  1.5 (22.2 / 36.3, 7.7 / 15.9), which has no engine in the app yet. In the app it hears an 8 s sentence
  in 0.8 s, loads in 50 ms (the file is memory-mapped) and adds about 600 MB. 0.6.0 also maps every
  transcribe.cpp model into memory, treats a language the model does not list as an error (the engine
  now drops such a hint in favour of the model's own detection, or English), and reports the detected
  language where the family does; Cohere's does not, so a pair heard by one model is told apart by the
  script of the text. Granite Speech 4.1 2B left the catalog: 3.3 GB and 3 to 4 s a sentence are not
  worth it once a 0.5 GB model hears both sides; an installed copy still runs through "Add a model
  file". Canary 180M, Canary 1B and the language detector were re-tested on 0.6.0.
- **Sets for English \u21c4 Japanese** (1.3): the pair is chosen as one thing in Settings, "Mid quality"
  (Cohere Nano + PLaMo 0.8B) or "High quality" (Cohere Nano + PLaMo 2B). One tap sets the speech model,
  the translator and "Write in"; About explains the two-model pipeline; Get downloads what is missing
  after a single internet question. A model that hears both sides is asked to tell them apart whatever
  "I speak" says (the row says so), and the detector and second set of ears are loaded only for
  one-language models. Measured on the ThinkPhone (8 GB) with its usual apps in the background: the
  Mid set peaks at 1.46 GB and answers about 1.2 s after the stop, the High set at 2.6 GB and about
  2.2 s. Parakeet Japanese with PLaMo 2B, by contrast, was killed by the low-memory killer twice at
  about 2.4 GB resident plus swap, which is why the pair rests on one small model. The rows steer by the
  phone's memory as sold (read once from `ActivityManager`): the best set that sits comfortably is marked
  "Recommended for this phone", a set on a phone with less than its comfortable figure warns that it is
  tight, and one below its least says it is not for this phone. The figures (Mid 4/6 GB, High 8/12 GB)
  are a judgment from the measured peaks and daily use on an 8 GB phone, where the High set ran but was
  too heavy beside other apps. A translator's "Recommended" badge follows the same steer, so the two
  lists never disagree. Other pairs will get their own sets.
- **A dictation that types nothing says why** (1.2.1): nothing heard, nothing recognized, another app
  has the microphone (Android's own silencing report), the microphone would not open or cut out, the
  model stopped answering (dropped and reloaded after 90 s), or the field refused the text (then it is
  on the clipboard). Each is a short notice on the strip and a warning in logcat.
- **About and licenses screen** (Settings): credits for Kaiboard, whisper.cpp, Whisper, parakeet.cpp,
  ggml and the Android libraries, each with its license text, as BSD-3 and MIT require.

See `KAIBOARD.md` in the parent project for the plan these came from.

- **The Interpreter** (1.3): a screen of its own for talking across a language pair, on the same
  models and the same pair as the keyboard's "Write in". Tap the microphone, speak either language;
  what was heard shows first, then the translation lands in large type with a flash at the edge.
  Scrap throws the turn away; Fix opens the heard words for correction and translates them again;
  a speaker button reads the translation with the phone's own voice for that language (Android's
  text-to-speech, so the voice has to be installed). "Face to face" splits the screen, the far half
  turned round for the person opposite, each half with its own microphone that says which language
  to expect; the half that is listening glows at its edge with the voice, and a translation that
  lands on a half is read out for it. Three doors: a twin-arrow key left of the keyboard's mic while
  "Write in" is a pair (its only gesture is a tap, and it doubles as the sign that dictations are
  being translated), a card at the top of the app's home, and a long-press launcher shortcut. The
  corner of the screen opens Jargon's settings (the system's back leaves); the title is the pair in
  use and a tap or hold on it offers the other installed sets, switching the same three settings the
  Settings page writes; a held text, heard or translated, goes to the clipboard.
- **The Interpreter's set is its own setting** (1.3): the keyboard's speech model and the Interpreter's
  set are chosen separately, so no keyboard choice can leave the Interpreter without models. The
  keyboard borrows the set's two models only while "Write in" is the set's pair; otherwise it uses the
  model chosen for dictation. The twin-arrow key is on the strip whenever a complete set is installed,
  outlined while the keyboard types as heard and filled while it translates; a tap opens a drawer
  above the strip with full rows (Type as heard, the pair, the languages written in lately, Open the
  Interpreter), which replaces the cramped labels of the mic's left slide for most people (the slide
  stays). The readback gets Copy and Speak, and a hold copies it. Settings is three sections:
  Keyboard (every model that hears, including the ones that can translate speech themselves; I speak;
  Write in, where the pair is offered "as the Interpreter"), Interpreter (the sets, with the memory
  steer), and Models on this phone (translators with Get and Remove and no radio, Add a model file).
  The Translation model and Translator headers are gone. Reworked again the same night on Will's
  review: the Interpreter section is one row per language pair (the phone is steered to the quality
  it has room for; a Quality button shows the pair's sets with the steer, About and Get), ready for
  more pairs; the files live on a Downloads page of their own (every model with its size, Remove
  behind an "are you sure", the translators to get, Add a model file), reached from one row that
  totals them; and the speaker buttons turn into a stop button while the voice is talking. The
  first-run welcome of a copy without models shows two doors instead of the whole list: Voice typing
  (the speech model this phone is steered to, its size, Get) and Interpreter (the pair's set for this
  phone, its two sizes, Get, through the same About and internet question), with "More choices" for
  the full list. Debug builds show it on demand: `am start -n <pkg>/kaizo.co.WhisperVoiceKeyboard.MainActivity --ez welcome true`.
  The loaded models moved out of the keyboard service into a process-wide `Engines` holder that
  the screen and the service share, so whichever opens first loads and the other finds the models
  there; the service's own logic is unchanged behind delegating properties, and it leaves the
  models alone on teardown while the screen is up. The Interpreter needs one of the sets (a speech
  model that hears both sides and a translator) and says so otherwise. Measured on the test
  ThinkPhone with the Mid set, models cold: an 8 s Japanese clip heard in 1.3 s and translated in
  0.4 s; a 4 s English clip heard in 0.44 s and translated in 0.3 s; 1.44 GB peak for the process.
  Debug builds take a WAV in place of the microphone:
  `am start -n <pkg>/kaizo.co.WhisperVoiceKeyboard.InterpreterActivity --es wav /path/clip.wav`.

- **Speech model pass of 2026-12-24** (kaiboard-out/bench/ears-pass-2026-12-24): transcribe.cpp's own
  verified catalog, the Open ASR leaderboard snapshot and December's releases, then timings on the test
  phone. Cohere Transcribe 2.0 Nano is the best small model for English too (FLEURS en 4.05% against
  Canary 180M's 5.98%), so it is the recommended speech model on phones with 6 GB or more; Canary 180M
  stays the pick below that. Parakeet Redux (Moondream, 213 MB, 25 European languages, Portuguese and
  Slovene included, CC-BY-4.0, not NeMo-validated) joins the catalog: 0.36 s for a 4 s English sentence
  on the test phone through parakeet.cpp. A catalog model can now carry the memory range it is
  recommended for (`recommendedFromGb`, `recommendedBelowGb`). Whisper Small left the catalog the next
  day: worse than Cohere Nano on every language they share and four times slower, its 99 languages
  are better served by Qwen3-ASR 0.6B (30 languages) or Whisper Large v3 Turbo where they matter; an
  installed copy still runs as a hand-added file. Then, on Will's idea, a shelf: `shelf = true` models
  (Whisper Small back, Fluid Speech Mini, Parakeet Japanese, and the full-size Parakeet v3 and Ultra)
  are offered only under "Other models" on the Downloads page and join the Keyboard list once
  installed, so the featured list stays five rows and nothing is lost. A shootout on unscripted street
  speech with human subtitles (71 English, 66 European Portuguese clips; the pass's README) put Cohere
  Nano first in English at 8.5% word errors, Parakeet Ultra first in Portuguese, and Parakeet Redux
  level with its 941 MB original in both; it also found that Canary 180M Flash returns nothing at all
  on more than half of such clips (a passage it cannot decode empties the whole clip; not a 0.6.0
  regression, and Canary 1B does not share it), which its row now says. On those numbers Parakeet
  Redux became the recommended speech model for phones with less than 6 GB of memory and Canary 180M
  moved to the shelf; Cohere Nano stays the pick from 6 GB, now on a measured street-speech figure.

## Building

Submodules: `git submodule update --init whisper.cpp parakeet.cpp transcribe.cpp`, then
`git -C parakeet.cpp submodule update --init --depth 1 third_party/ggml`. Then run
`scripts/fetch-model.sh`, which downloads the built-in model (`ggml-tiny.en-q8_0.bin`, 44 MB, not in git) and
checks its SHA-256. Needs JDK 17, the Android SDK
(platform 34), NDK 25.2.9519653 and CMake 3.22.1.

## Credits

Used today:

- **Kaiboard** by [Kai / kaisoapbox](https://github.com/kaisoapbox/kaiboard), BSD 3-Clause. This
  project is a fork of it and exists because of it: the keyboard, the whisper.cpp integration,
  the interface and the idea are Kai's.
- **whisper.cpp** by Georgi Gerganov and contributors, MIT, and **Whisper** by OpenAI, MIT.

Offered for download in Settings, not bundled:

- **parakeet.cpp** by its authors, MIT.
- **Fluid Speech Mini** by FluidVoice Labs, CC BY 4.0, built on NVIDIA Parakeet TDT 0.6B v3 (CC BY 4.0).
- **Canary 180M Flash** and **Canary 1B v2** by NVIDIA, CC BY 4.0, converted by handy-computer.
- **Kirinki** (the runtime) and **Kirinki-Global** (the model) by Feanor Labs, Apache 2.0; the model is a
  distillation of Cohere Transcribe 2.0 Nano by Cohere, Apache 2.0.
- **Parakeet TDT-CTC 0.6B Japanese** by NVIDIA, CC BY 4.0, converted for parakeet.cpp by kun432.
- **llama.cpp** by Georgi Gerganov and contributors, MIT (the translator's engine).
- **Qwen3-4B-Instruct-2507** by Alibaba Cloud, Apache 2.0, quantized by Unsloth.
- **Cohere Transcribe 2.0 Nano** by Cohere, Apache 2.0, converted for transcribe.cpp by handy-computer.
- **PLaMo 3 Translate 2B and 0.8B** by Preferred Networks, Inc., PLaMo Community License (downloaded from their repository, never bundled).
- **GitHub and X marks** from Simple Icons, CC0.
  CC BY 4.0 requires crediting it as "Fluid Speech Mini by FluidVoice".
