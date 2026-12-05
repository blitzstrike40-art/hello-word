# Middle Click Swap (Fabric, Minecraft 1.21.11)

Middle click while looking at an entity: swaps to slot 2, left-clicks (attacks), swaps back to slot 1, all in the same tick.

- Rebind the key: Options > Controls > Middle Click Swap. Vanilla "Pick Block" is also middle mouse by default; unbind or rebind it.
- Config: config/middleclickswap.properties (swapSlot=2, returnSlot=1).
- Do not install together with the other "Attribute Swap" mod; they do the same job.

## Build
Local: JDK 21 + Gradle 9.2.1, run `gradle build`; jar in build/libs/ (use the one without -sources).
GitHub: push this folder to a repo; Actions builds it; download the artifact.
