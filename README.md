<div align="center">
  
<a href="https://modrinth.com/mod/gracebound/versions?l=neoforge"><img src="https://raw.githubusercontent.com/intergrav/devins-badges/refs/heads/v3/assets/cozy/supported/neoforge_64h.png" alt="Available for NeoForge"></a><br>
<a href="https://modrinth.com/mod/gracebound" target="_blank" rel="noopener noreferrer"><img src="https://raw.githubusercontent.com/intergrav/devins-badges/refs/heads/v3/assets/compact-minimal/available/modrinth_46h.png" alt="Available on Modrinth"></a>
<a href="https://www.curseforge.com/minecraft/mc-mods/Gracebound" target="_blank" rel="noopener noreferrer"><img src="https://raw.githubusercontent.com/intergrav/devins-badges/refs/heads/v3/assets/compact-minimal/available/curseforge_46h.png" alt="Available on CurseForge"></a>
<a href="https://github.com/JevenDev/Gracebound" target="_blank" rel="noopener noreferrer"><img src="https://raw.githubusercontent.com/intergrav/devins-badges/refs/heads/v3/assets/compact-minimal/available/github_46h.png" alt="Available on GitHub"></a>
  
</div>

![gracebound banner](https://cdn.modrinth.com/data/cached_images/c94476a12bd54ec3618c1154af93c256ef3c4093.png)

<div align="center">
  <img
    src="https://i.imgur.com/DsFmIdF.gif"
    alt='Grace guidance destination'
    width="49%"
  />
</div>
<br>

Gracebound adds a summonable **guidance trail** inspired by Elden Ring's "Guidance of Grace". Press `G` to call a current of golden light that reveals your bearing for a few seconds, then fades back into the world.

By default, Gracebound calls itself once after death and guides you back toward your last known death location. Holding a compass changes the destination when Grace is called.

- **Death guidance** points toward your last death location `ON / configurable`
- **Recovery compass guidance** points toward your recovery compass target (aka death location) `Configurable / not required if "Death Guidance" is ON`
- **Regular compass guidance** points toward world spawn
- **Lodestone compass guidance** points toward the compass' linked lodestone
- **Remembered portal guidance** leads toward a known portal when the destination is in another dimension

Gracebound remembers genuine portal transitions during the current play session. When a destination is in another dimension, Grace leads toward the first known portal on the route and resumes guidance after you cross. If no route is known, it tells you instead of pointing in the wrong direction.

![features](https://cdn.modrinth.com/data/cached_images/ec0e4dc78ec1a652eb11b233dd2926f7461fe770.png)

<div align="center">
  <img
    src="https://i.imgur.com/b7zoVjR.gif"
    alt='Gracebound guidance example'
    width="49%"
  />
  <img
    src="https://i.imgur.com/8434y3I.gif"
    alt='Gracebound guidance example'
    width="49%"
  />
</div>
<br>

Gracebound is designed to feel lightweight and atmospheric rather than intrusive. Each call dramatically materializes, sends bright pulses and sparks toward the destination, then fades after four to six seconds. Near its destination, Grace curls downward into a small arrival bloom.


Current functionality includes:

- A signature golden **grace guidance trail**
- A dedicated **Call Grace** action
- Automatic one-time calling after death
- Compass-based guidance overrides
- Support for regular, recovery, and lodestone compasses
- Remembered cross-dimension portal routes
- Moving pulses, sparks, summon audio, and an arrival chime
- Fade in/out behavior
- Adjustable call duration, pulse count, origin, distance, and vertical offset
- Optional client-side guidance messages
- Per-compass guidance toggles

<div align="center">
  <img
    src="https://i.imgur.com/vnPzn3j.gif"
    alt='Gracebound guidance example'
    width="49%"
  />
  <img
    src="https://i.imgur.com/QqrzDbl.gif"
    alt='Gracebound guidance example'
    width="49%"
  />
</div>
<br>

![keybinds](https://cdn.modrinth.com/data/cached_images/201d5ce49ba16974e3c3b0b562c392e03f38e35f.png)

## Default keybinds

- **Call Grace** - `G`
  - Reveals the current guidance target for a few seconds
  - Calling it again restarts the effect
  - Grace is also called once automatically after death by default

## Installation modes

Gracebound supports both client-only use and an enhanced server installation. **NeoForge and ToucanLib are required alongside Gracebound wherever Gracebound itself is installed.**

| Setup | What you get |
| --- | --- |
| **Client-only fallback** | Install Gracebound and ToucanLib on the client. You can join servers that do not have either mod and still use personal death, compass, lodestone, and remembered-portal guidance. Other players' Grace calls are not shown, server settings are unavailable, and Gracebound cannot clear the server-owned last-death location after arrival. |
| **Client + server enhanced** | Install Gracebound and ToucanLib on the server and participating clients. The server can synchronize whether players see one another's Grace calls, the default guidance mode, death guidance without a recovery compass, and whether reaching a death location clears it. |

Installing Gracebound on the server does not replace the client installation: each player who wants to see and call Grace still needs Gracebound and ToucanLib on their own client. Without server support, Gracebound intentionally falls back to private guidance with an **On Death** default, death guidance enabled, and death-location clearing disabled.

![configuration](https://cdn.modrinth.com/data/cached_images/a9bf17e3498b0933f2332ceeb812d0166a889f2e.png)

## Configuration

Gracebound includes in-game/client configuration options for tuning how guidance behaves and looks.

You can configure:

- **Enable Fading**
  - Toggles fade in/out behavior
- **Fade In Ticks**
  - Controls how quickly the guidance appears
- **Fade Out Ticks**
  - Controls how quickly the guidance disappears
- **Call Duration**
  - Controls how long each invocation remains visible, from four to six seconds
- **Call Pulses**
  - Chooses whether two or three bright pulses travel through each call
- **Call After Death**
  - Toggles the automatic one-time invocation after death
- **Beam Origin Offset**
  - Adjusts how far forward the stream starts from the player
- **Beam Start Distance**
  - Adds extra distance before rendering begins
- **Grace Vertical Offset**
  - Moves the trail origin up or down from the player's chest
- **Max Beam Distance**
  - Controls the maximum visual guidance distance
- **Show Guidance Messages**
  - Toggles small client-side status messages
- **Compass Guidance Toggles**
  - Enable or disable guidance for:
    - lodestone compasses
    - recovery compasses
    - regular compasses

When Gracebound is installed on the server, server owners can configure enhanced behavior with these gamerules:

- `graceboundShowOthersGuidance`
- `graceboundDefaultGuidanceMode` (`0` = On Death, `1` = Always, `2` = Off)
- `graceboundShowDeathGuidanceWithoutRecoveryCompass`
- `graceboundWipeDeathLocationOnArrival`

![compatibility](https://cdn.modrinth.com/data/cached_images/1252c11050b7daf8b8621712b58dd1005e7ba982.png)

## Compatibility

Gracebound currently includes optional compatibility support for:

- **[Xaero's Minimap](https://modrinth.com/mod/xaeros-minimap)**
  - Adds Gracebound guidance visuals to the minimap when available
- **[Xaero's World Map](https://modrinth.com/mod/xaeros-world-map)**
  - Adds Gracebound guidance visuals to the world map when available
- **[Antique Atlas](https://modrinth.com/mod/antique-atlas-4)**
  - Adds Gracebound guidance overlays to the atlas when available

These mods are optional. Gracebound can still be used without them.

If there is a specific mod you would like compatibility support for, feel free to open an issue on the [GitHub](https://github.com/JevenDev/Gracebound/issues) repo.

![roadmap](https://cdn.modrinth.com/data/cached_images/04825ea0e2e5462ffa075e783ca38b0c63a36d34.png)

## Version and Loader

- ✅ **NeoForge 1.21.1** [Active development]
- ⛔ **NeoForge 1.20.1** [Not planned]
- ⛔ **Forge 1.21.1** [Not planned]
- 🚧 **Forge 1.20.1** [Planned port]
- 🚧 **Fabric 1.21.1** [Planned port]
- 🚧 **Fabric 1.20.1** [Planned port]

## Planned Features

- More visual polish for the signature guidance trail
- More map/minimap compatibility support for mods like Map Atlases/JourneyMap (if demand is there)
- More optional server-side controls for pack/server owners
- Persistent per-world portal memory
- API for adding custom destinations, entity targeting, and structure targeting. Good for mod developers/modpack creators.

![credits & license](https://cdn.modrinth.com/data/cached_images/5fd3ad80e342e6985dd6ebda1f7afd9c48749fce.png)

## License

This project is licensed under the **[GNU General Public License v3.0](https://www.gnu.org/licenses/gpl-3.0.en.html)**.

Feel free to use this mod in modpacks, videos, etc. Just provide a link back to this page if possible :)

Looking to port the mod to your favourite loader/version outside of my scope? Feel free to, and let me know so I can add a sub-section to direct users to it!

For any general queries/unlisted questions, DM me on Twitter (@prodbyjvn) / Discord (ijvn).

<div align="center">
  
  <p><strong>⚠ <em>This mod ONLY exists on Modrinth & CurseForge as of April 2026. Any sites hosting this mod outside of Modrinth/CurseForge are not official releases.</em> ⚠</strong></p>
  
</div>
