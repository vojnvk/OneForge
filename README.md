# OneForge

OneClient for Minecraft **1.8.9 on real Forge** (11.15.1.2318). **Injection friendly.**

An unofficial fork of [Polyfrost OneLauncher](https://github.com/Polyfrost/OneLauncher), not affiliated with Polyfrost or Mojang. Polyfrost ships the modern OneClient for 1.8.9 only on Fabric (Ornithe); this fork converts that mod set so it runs on Forge.

## Install

You need Windows and a Microsoft account that owns Minecraft.

1. Download `OneForge.exe` from [Releases](../../releases) and run it. It is not signed, so SmartScreen may warn.
2. Sign in and launch **1.8.9 Forge**. The game, Java and the mods install themselves.

The exe carries the converted mods, which are other people's work, so **keep the repository and its releases private**. The source here does not contain them.

The first launch turns off the other mods in that instance. Mods you add or turn on later stay on.

### Build the mods yourself

Needed only to update the mods, and for a build without them. It needs Python 3 and the official [OneClient](https://polyfrost.org/projects/oneclient): start **1.8.9 Fabric** there once until the menu shows, start **1.8.9 Forge** once in OneForge with **MixinBooter 12.5** added as `!mixinbooter-12.5.jar`, close everything, then:

```
cd forge-port
python -I build.py
python -I install.py
```

`python -I install.py undo` restores the instance as it was before the first install; later mod changes there are lost. It only undoes what `install.py` did. `bundle.py` puts the result into an exe.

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
- Multiplayer, and other Forge mods alongside it, are little tested. Everything has run on one PC only; a clean PC is untested.

**If it does not start**

| Problem | Do this |
|---|---|
| `no jars in ...oneclient-forge` | delete `%APPDATA%\Polyfrost\OneClient\oneclient-forge\pack.id` and launch again |
| `build.py` fails in `collect.py` or `rename.py` | start 1.8.9 Fabric once in the official launcher |
| the overlay reports another missing field | open an issue with the field name |
| the game crashes | attach `%APPDATA%\Polyfrost\OneClient\clusters\1.8.9 Forge\cluster-output.log`, and remove personal data from it first |

## Building the launcher

`cargo build --release --locked --bin oneclient_app` gives a launcher without the mods. Changing `forge-port/VERSION` on `main` makes GitHub Actions build the release; it takes the mods from the `mods-pack` branch and refuses to run while the repository is public. The upstream workflows were removed because they publish Polyfrost's own packages.

## License

GPL-3.0, see [LICENSE](LICENSE) and [ATTRIBUTION.md](ATTRIBUTION.md). Modified from OneLauncher commit `2a56e929` in December 2026. The [original README](README.upstream.md) is kept.
