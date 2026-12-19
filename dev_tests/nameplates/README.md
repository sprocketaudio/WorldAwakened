# Mutation nameplate client checks

Run from the repository root with Java 25:

```powershell
.\gradlew.bat --offline -I dev_tests/nameplates/run.gradle runClient
```

This fixture opens the disposable development world `WA-Port-1797361855846` in `build/port/hud-client`. It clears an arena around the test origin and creates controlled authored, generated and replica-marked mutation cases plus an ordinary named mob. Do not run this against a personal save. The fixture is excluded from the released JAR.

Assertions use Minecraft's real renderer extraction and the production client visibility policy. Checks cover nearby names, walls, a floor between camera and mobs, inside/outside the 12-block boundary, third-person camera position, the disabled setting, ordinary names, UUID persistence and reconnecting to the saved world. The replica-marked actor is reduced in scale; this fixture isolates nameplate behavior rather than re-testing replication spawning. The save/reload check deliberately persists the former always-visible flag and verifies that normal loading clears it without changing names or mutation IDs.

The wall screenshot also shows mutation outlines remaining visible when their own style permits that. Ordinary names retain Minecraft's normal behavior, including the vanilla see-through pass. WA mutation text has no see-through pass.

The controlled 96-mob client check measured 1,920 visibility evaluations in 0.67 ms with 96 fresh rays on the development machine. Repeated queries used the current-tick cache. This measures the WA nameplate path, not whole-frame FPS, mob AI or dedicated-server performance. Unit tests additionally check 5,000 candidates against the 128-ray frame cap.

Screenshots and logs are local development artifacts: `build/port/hud-client/screenshots/nameplates-*.png` and `build/nameplate-client.log`. Jade's provider and entity names are unchanged, and the fixture checks that its setting remains independent. The actual Jade tooltip UI and a second connected observer were not verified live.
