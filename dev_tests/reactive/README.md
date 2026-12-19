# Reactive move server fixture

The Java fixture runs on a NeoForge GameTest server alongside World Awakened. It verifies the actual server handlers against three equipped entity species, Barbed opening and subsequent attackers, ring support and wall blocking, raised-player clearance, grounded-player hits and the one-hit limit.

It supplies spawn permission for replicas to isolate replication from variable vanilla light checks. Test players bypass the client-loaded immunity check and the Flaring caster supplies a controlled target. These are automated server checks. They do not establish visual readability or compatibility with moving ship physics.

The local runner and logs are in build/port/reactive.gradle, build/reactive-server.log and build/reactive-build.log. The fixture is source only and adds no runtime content to the released mod.
