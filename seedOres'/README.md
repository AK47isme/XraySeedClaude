# Seed Ores

Client-side Fabric mod for Minecraft Java 26.3. It outlines where the world seed says
veins should start: blue for diamonds, brown for ancient debris.

## Install
1. Install Fabric Loader and Fabric API for 26.3.
2. Put `seedores-1.0.0.jar` in your `mods` folder.

## Use
- `!seed <seed>` in chat turns the boxes on (the message is not sent).
- `!seed off` turns them off.

## Build
With JDK 25: `./gradlew build` (Windows: `gradlew.bat build`). The jar is in `build/libs/`.

## Limits
- Diamonds: only the first vein attempt of each of the four diamond types per chunk.
- A box can be empty (caves, air exposure, mined blocks).
- Many servers ban ore finders. Use it only where allowed.
