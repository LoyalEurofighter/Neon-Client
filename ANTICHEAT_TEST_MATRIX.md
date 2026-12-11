# Local Anticheat Lab — Test Matrix

Use this matrix on your own local Paper/Purpur server (`localhost`, e.g. with GrimAC or your custom anticheat) to record detection latency, bypass gaps, and legit false positives. Use `.config save anticheat-lab` to preserve repeatable test presets and `.panic` to reset cleanly between runs.

| Module | Test Settings | Expected Server Check | Actual Flag / Latency | Legit False-Positive Check | Notes |
|--------|---------------|-----------------------|-----------------------|----------------------------|-------|
| `AutoSprint` | `PauseOnUse=true` | None (vanilla-valid) | _TBD_ | Verify sprinting while eating/sneaking does not flag | Baseline legit control |
| `SafeWalk` | `OnlyOnGround=true` | None (vanilla ledge clip) | _TBD_ | Verify bridging near edges | Compare vs sneaking |
| `FastPlace` | `Delay=0, BlocksOnly=true` | FastPlace / BadPackets | _TBD_ | Verify rapid legit right-clicking | Enable `PacketLogger` (`LogC2S=true`) |
| `NoFall` | `MinFall=2.5` | GroundSpoof / NoFall | _TBD_ | Test ladders, water drops, elytra | Compare `onGround` packets |
| `Step` | `Height=1.0` -> `2.0` | Simulation / Step | _TBD_ | Test stairs, slabs, jump boost | Confirm reset on `.toggle Step` |
| `Flight` | `Speed=0.05` | Simulation / Fly | _TBD_ | Verify Creative/Spectator toggle | Confirm `allowFlying` restored |
| `Timer` | `Multiplier=1.05, 1.2, 2.0` | Timer / Balance | _TBD_ | Test lag spikes / 15 TPS | Compare against `TpsTracker` |
| `Speed` | `Speed=0.34, AutoJump=true` | Simulation / Strafe | _TBD_ | Test Soul Speed, Swiftness II, Ice | Verify `RubberbandPause` on setback |
| `AutoTotem` | `Strict=false, Health=12` | Inventory / BadPackets | _TBD_ | Verify no clicks while chest open | Check `currentScreen` guard |
| `Reach` | `EntityReach=3.5` | Reach | _TBD_ | Test 200ms ping legit hits | Vanilla server also enforces hard cap |
| `KillAura` | `Range=3.5, Cooldown=true, SilentRotate=true` | Aim / Rotation / MultiAura | _TBD_ | Test fast legit flicks | Verify `FriendManager` exclusion |
| `Nuker` | `Range=3.5, BlocksPerTick=2` | FastBreak / BlockBreak | _TBD_ | Test Haste II + Efficiency V | Compare `PacketLogger` |
| `Scaffold` | `SilentRotate=true, Tower=false` | Scaffold / Rotation / AirPlace | _TBD_ | Test legit god-bridging | Test with `Tower=true` separately |
| `MaceSwap` | `MinFall=2.0, SwapDelayMs=75` | BadPackets / SlotSwap | _TBD_ | Test rapid legit hotbar scroll during fall | Verify `SwapDelayMs` prevents instant swap-back flags |
| `AutoFish` | `MinDelayMs=180, MaxDelayMs=420, MinDurability=5` | BadPackets / Interact | _TBD_ | Test normal manual fishing | Verify `currentScreen == null` guard |
| `ElytraCruise` | `CruisePitch=2.0, Bounce=false` | Simulation / Elytra | _TBD_ | Test smooth manual gliding | Test `Bounce=true` strictly on local GrimAC lab |
| `AutoFarm` | `Range=4.0, MinDelayMs=120, MaxDelayMs=260` | FastBreak / Interact | _TBD_ | Test manual harvesting | Verify `currentScreen == null` guard |
