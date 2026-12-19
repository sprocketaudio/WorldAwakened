# Barbed volley combat check

Run from the repository root with Java 25:

```powershell
.\gradlew.bat --offline -I dev_tests/barbed/run.gradle runGameTestServer
```

The test fixture is added only to this development run, never the released JAR. It uses actual Endermen, world collision shapes and the normal server tick handler. Controlled player actors bypass the client-loaded immunity check so damage can be asserted without a connected client. A teleport event and relocation exercise the normal cancellation listener.

Checks cover a point-blank three-spike overlap, ranged damage, moving after aim lock, placing solid cover after lock, teleport cancellation, source removal, death and a second nearby source waiting for the shared pause. Every scenario must first enter its warning so an inactive actor cannot produce a false pass.

These automated checks do not establish human reaction time or readability in a moving crowd. The client smoke run separately checks the three rendered spike phases, cue playback and cleanup on an Enderman in an enclosed area. A second connected observer and human multiplayer combat remain separate verification tasks.

Recorded client results: three displays and one warning cue, followed by complete cleanup. A stationary survival player finished at 14/20 health; a separate post-lock sidestep finished at 20/20. The enclosed scene included an Enderman and three stationary zombies. This is controlled client verification, not a human multiplayer combat session.
