# Industrial Epoch · 工业纪元

[简体中文](README.md) · [Download desktop 0.75.2-art06](https://github.com/akafjzfan-droid/industrial-epoch/releases/download/v0.75.2-art06/industrial-epoch-0.75.2-art06.jar) · [Release notes](https://github.com/akafjzfan-droid/industrial-epoch/releases/tag/v0.75.2-art06) · [Development history and test results](HISTORY.md#english)

**Mindustry desktop mod · Tested on build 160.8 · Java 17**

Your first workshop on Ironwall has no electricity. Fire bricks, cast parts and make steel. Pipe river water to a boiler so a steam workshop can turn out the parts for a generator. Once the assembly bench has power, put your first motors to work drilling a distant copper deposit.

![Pipe runs and power nodes connecting processing equipment in the Standard industrial yard](screenshots/factory.png)

*The industrial yard, steam loop and research tree were captured in the 0.75.2-art06 desktop client.*

## Get started

1. Download the **JAR** above. Import it from a local file in Mindustry’s Mods menu, then restart when prompted. Back up existing saves before upgrading. Keep one copy of the mod with the internal ID `blackstart` enabled.
2. For the campaign, choose **Play → Campaign → Ironwall → Valley Settlement**. Spend your first steel on construction as you go. The sector tracks how much you made, including steel already used.
3. To try the machines first, play a custom map or sandbox. Easy and Standard industrial maps also offer the full set of unit factories. Engineering and Realistic maps each have a more limited equipment selection.

## The Ironwall campaign

| Sector | What you build |
| --- | --- |
| **Valley Settlement** | Begin with mechanical drills, research six technologies and produce 40 steel. Keep the depot standing, gather launch supplies and trigger the last three waves when ready. |
| **Steam Works** | Treat boiler water and route condensate back from the workshop. Machine the parts for a generator frame and run the motor assembly bench on steam-generated power alone. |
| **Expansion Frontier** | Produce graphite, metaglass and silicon locally. Mine copper with your first electric drill, commission a second one and keep the supply routes to your outlying mines running. |

Research carries over between sectors. Each base tracks its own production and defense. Imported goods can pay for construction, but only local output counts toward production goals. New Valley Settlement bases use the revised map without titanium ore. Existing bases keep their saved terrain.

### Choosing a research path

The reduction furnace opens two branches. Research both the brick kiln and the foundry to unlock a choice between more storage and steel production. If your depot is full of bricks but a research payment fails, move those bricks into the core. Research draws from the current base’s core. Later milestones unlock steam equipment and electrical machinery.

![Ironwall research tree and available resources](screenshots/research-en.png)

## Production and power

**Closing the steam loop.** Four workshop batches yield eight basic mechanical parts. Four go into generator components, two upgrade the frame and two go into the first motor. If the first-power objective stalls, check whether a battery or a second type of generator is still connected to the assembly grid.

![An industrial test layout with water intake, treatment and a steam return loop](screenshots/steam.png)

**Running a larger factory.** Beyond the campaign, link oil refining, chloralkali processing, aluminium production and motor assembly. A refinery has four outlets. If production stops, check each downstream buffer. Sort metal scraps for remelting and reclaim water and alkali from wastewater.

**Managing the grid.** Transmission lines have capacity limits and losses. Generators take time to start, and a battery’s discharge rate limits the load it can carry. Use the grid view to inspect islands, lines and frequency, set transfer limits and restore service one section at a time.

- On a grid formed by controlled generators, power imbalance drives frequency changes and the governors respond. With active vanilla generation, Standard mode estimates frequency from unmet demand. Compatibility mode uses a fixed reference.
- To connect two live islands, both frequencies must stay within **49.7–50.3 Hz** and within **0.3 Hz of each other** for **one second**. For example, 49.8 Hz and 50.2 Hz are each in range, but the 0.4 Hz gap still blocks the connection.

## Unit production

Open **Units** on a regular custom map or an Easy or Standard industrial map. The Armored Vehicle Works, Aircraft Works and Engineering Vehicle Works each offer two production lines. Six lines span T1–T5 for **30 unit models**, alongside **eight fixed turrets**. Assign trucks to supply factories from storage or use engineering vehicles to help with construction. The first three Ironwall sectors follow the early research path. Try the full roster outside the campaign.

![A showcase yard with thirty units and four of the eight turrets](screenshots/showcase.png)

*Showcase captured in 0.75.1-art05. It displays all 30 units and four of the eight turrets.*

## Build and verify

Use JDK 17 and your local Mindustry 160.8 desktop engine. Put the game’s `desktop.jar` in `libs/desktop.jar`, then run these commands from the repository root. The first builds offline. The second packages the result using the release compression settings.

```sh
java tools/Build.java
python tools/package_release.py
```

The Java command also accepts an absolute path to the engine. The output is `dist/industrial-epoch-0.75.2-art06.jar`. See the [test record and pinned toolchain](HISTORY.md#english) and [SHA256 checksums](downloads/SHA256SUMS.txt). Use identical files on all peers when testing multiplayer.

## License

Copyright (C) 2026 akafjzfan-droid. Original code and assets are licensed under the [GNU GPL version 3 only](LICENSE) (`GPL-3.0-only`), except where third-party terms apply. Retain copyright and license notices and provide corresponding source as required by the GPL. The software comes without warranty. Mindustry and other third-party dependencies, code and assets retain their own copyrights and licenses.
