# On-hit burst verification

The source fixture registers a NeoForge GameTest named worldawakened:burst. It checks an accepted Slowness application, a shorter effect refreshed to the configured duration, a resisted application and a zero-chance roll. Burst cooldown consumption confirms that only accepted application reached the emission path.

The local runner is build/port/burst.gradle. Logs are build/burst-server.log. The isolated client burst runner and screenshots are build/port/burst-client.gradle and build/port/hud-client/screenshots/journal-burst-*.png. The client checks actual victim particle delivery and Slowness presentation. Two connected human observers and pack-provided custom effects are not covered.
