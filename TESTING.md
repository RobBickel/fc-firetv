# fc-firetv testing

| Layer | Tool | What | Gate |
|---|---|---|---|
| Unit | (in fc-kotlin-core) | QoE state machine, catalog parsing, Media3 → QoE bridge | PR (in that repo) |
| E2E (emulator) | Compose UI test, `connectedDebugAndroidTest` | Launch → D-pad → play → first frame → Back restores focus. Located by content descriptions only (VoiceView labels). Stream is the shared fc-contracts HLS fixture served by on-device MockWebServer. | PR |
| Perf | Macrobenchmark (not yet) | Cold start, TTFF, frame timing, PSS | Release, once measured on a real Fire TV stick |
| On-device | (not yet) | Real stick over `adb connect`: playback, memory, remote | Release |

**Emulator canvas:** tests run at 1920×1080 @ 320 dpi (960×540 dp), the Fire TV canvas. On the default phone canvas (≈1009×491 dp) the second rail is partly off-screen and D-pad Down does not land on the tile below. That's a real layout issue for `fc-android`, not a Fire TV one.

**Bug caught on first run:** requesting focus from the screen-level `LaunchedEffect` crashed on launch (`FocusRequester is not initialized`) because lazy rows attach items a frame later. Focus is now requested from the tile's own effect.

**Running against local services** (emulator or a stick over USB/ADB). The catalog uses `localhost` URLs, so forward the dev ports:
`adb reverse tcp:8090 tcp:8090` (DRM), `tcp:8091` (content origin: `python3 ../fc-contracts/scripts/serve-streams.py`), `tcp:8092` (QoE ingest).

**Not yet run on a device or emulator (no image installed since 2026-11-10):** protected playback (ClearKey via Media3 against fc-drm-server), CMCD on segment requests, bandwidth seeding, QoE delivery, and the updated WatchFlowTest. All are unit-tested in fc-kotlin-core and compile into the app.
