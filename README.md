# LookBot
Client-side Fabric mod for Minecraft 26.1.2 (needs Fabric API, Java 25).

- `/spawn [username]` – spawns a stationary bot in front of you (singleplayer only)
- `/despawn` – removes it
- Right-click the bot while holding a shield – it takes one, equips it offhand and raises it

Build: push this folder to GitHub; the Actions run builds the jar (Actions tab > latest run > lookbot-jar).
Or locally: `gradle build` -> build/libs/lookbot-1.0.0.jar
