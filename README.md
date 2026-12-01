# OneForge

OneClient for Minecraft **1.8.9 on real Forge** (11.15.1.2318). **Injection friendly.**

An unofficial fork of [Polyfrost OneLauncher](https://github.com/Polyfrost/OneLauncher), not affiliated with Polyfrost or Mojang. Polyfrost ships the modern OneClient for 1.8.9 only on Fabric (Ornithe); this fork converts that mod set so it runs on Forge.

There are two parts:

| Part | What it is | Where |
|---|---|---|
| Launcher | OneLauncher that offers only 1.8.9 Forge | `OneForge.exe` in [Releases](../../releases) |
| Conversion | scripts that turn your own OneClient Fabric mods into Forge ones | [`forge-port`](forge-port) |

**The exe alone starts plain Forge.** The converted mods are other people's work, so they are not in this repository. You build them on your own PC.

If your release has `OneForge-mods.zip` (private releases only), skip the building: start **1.8.9 Forge** once in `OneForge.exe`, close the game and the launcher, unpack the zip and run `install.bat`. Keep that zip private.

## Install

You need Windows, a Microsoft account that owns Minecraft, and Python 3.

1. Install the official [OneClient](https://polyfrost.org/projects/oneclient), sign in, and start **1.8.9 Fabric** once until the menu shows. This downloads the mods the conversion reads. Close the game and the launcher.
2. Download `OneForge.exe` from Releases and start it. Start **1.8.9 Forge** once, then close the game.
3. Add **MixinBooter 12.5** to the 1.8.9 Forge instance as `!mixinbooter-12.5.jar`, then start the game once more and close it.
4. Build and install, with the game and launcher closed:
   ```
   cd forge-port
   python -I build.py
   python -I install.py
   ```
5. Start **1.8.9 Forge**.

`install.py` turns off the other mods in that instance and sets its Java arguments. To go back, with the game closed: `python -I install.py undo`. It restores the instance as it was before the first install, so later mod changes there are lost.

### Česky

1. Nainstaluj oficiální OneClient, přihlas se a jednou spusť **1.8.9 Fabric** až do menu.
2. Stáhni `OneForge.exe` z Releases a jednou spusť **1.8.9 Forge**.
3. Přidej do instance **MixinBooter 12.5** (`!mixinbooter-12.5.jar`) a spusť ji ještě jednou.
4. Se zavřenou hrou i launcherem: `cd forge-port`, `python -I build.py`, `python -I install.py`.
5. Spusť **1.8.9 Forge**. Zpět: `python -I install.py undo`.

## What changed

**Launcher**
- Only 1.8.9 Forge is listed, created and launched. Other instances stay on disk, hidden.
- The New Instance button is gone and self-update is off.

**Game**
- The Fabric mods are renamed from Ornithe to Forge (SRG) names and downgraded from Java 25 to Java 8.
- `OneClientForge.jar` stands in for Fabric Loader; MixinBooter runs the mixins; a patched Pylon provides LWJGL 3.
- The vanilla HUD is drawn inside Forge's overlay events, so the mods' changes to it work.
- **F9** in the menus opens an account screen: switch between the account you launched with and offline names, for servers that allow them. It needs a Microsoft account, and stores names only.

**Why it works:** Fabric and Forge 1.8.9 change the same game. They differ in internal names, Java version, loader and in what Forge itself rewrites, and each of those can be converted.

## Injection friendly

Pylon replaces LWJGL 2, and overlays that read LWJGL 2's internal `Display` fields fail there with `NoSuchFieldError: width`. The patched Pylon has `x`, `y`, `width`, `height`, `title`, `fullscreen` and `window_created` again, with live values. `window_resized` and `window_resizable` exist but always read false. Other fields, such as `display_impl`, are still missing.

This is compatibility only: nothing hides an overlay from a server. Follow the rules of the server you play on, and only inject programs you trust, because they can read your login session.

## Known problems

- 73 of 77 mods run. Missing: **Sarcio**, **AsyncLogger**, **SmartSearch**, and **ForgeCompat** (pointless on Forge).
- Forge HUD events other than ALL, TEXT, CROSSHAIRS and HOTBAR are not sent, so Forge mods that hide only hearts, food or chat may not work. Perspective-aware item models lose their transforms.
- A few mixins are off: Argentum's cloud rendering, Cera's emissive item textures, part of CrashPatch, PolyPlus pack sharing and client brand.
- The menu still says "Fabric 1.8.9" under the player name. The launcher still carries the OneClient name and icon.
- Installed modpacks and imports that are not 1.8.9 Forge are hidden and cannot be launched.
- The conversion is tied to specific mod versions. After a OneClient mod update it may need changes in `forge-port/post`.
- Multiplayer, and other Forge mods alongside it, are little tested. The whole conversion has run on one PC only.

**If it does not start**

| Problem | Do this |
|---|---|
| `no jars in ...oneclient-forge` | run `build.py` and `install.py` |
| `Add !mixinbooter-12.5.jar` | step 3 |
| `build.py` fails in `collect.py` or `rename.py` | start 1.8.9 Fabric once in the official launcher (step 1) |
| the overlay reports another missing field | open an issue with the field name |
| the game crashes | attach `%APPDATA%\Polyfrost\OneClient\clusters\1.8.9 Forge\cluster-output.log`, and remove personal data from it first |

## Building the launcher

`cargo build --release --locked --bin oneclient_app`, or change `forge-port/VERSION` on `main` and GitHub Actions makes the release. The upstream workflows were removed because they publish Polyfrost's own packages.

## License

GPL-3.0, see [LICENSE](LICENSE) and [ATTRIBUTION.md](ATTRIBUTION.md). Modified from OneLauncher commit `2a56e929` in December 2026. The [original README](README.upstream.md) is kept.
