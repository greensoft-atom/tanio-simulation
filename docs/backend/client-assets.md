# Client Assets and Data: Screens, Skins, Colours, Sounds, Saved Data

Status: **EXTRACTED** (client facts, §1–§7) plus the work list for our client (§8, checked 2026-12-25, R43). Requirement R11.
Source: the Unity project in `docs/mobile-client/assetripper/ExportedProject`. Numbers as data:
`docs/mobile-client/extracted/game-data.json`. How the code works: `client-code-flows.md`.

## 1. The project

| Item | Value |
|---|---|
| Unity | 2017.1.3p4, landscape only |
| App | "War.io Tanks !" 1.5.0, `com.rappidstudios.tankwar`, protocol version 1007 |
| Needed plugins | TextMeshPro (text), DOTween (animations), Toony Colors Pro 2 (cartoon look) |
| Plugins we replace or drop | SmartFoxServer client, Unity IAP, VoxelBusters (share, rate, leaderboard), Chartboost, AdMob, Unity Ads, Unity Analytics |
| Content | 14 prefabs, 46 meshes, 127 materials, 116 textures, 166 sprites, 12 sounds. Except for one splash picture, all sprites are used |

## 2. Screens, and what they need from our server

| Original screen | Content | In our game it needs |
|---|---|---|
| Main | name field (16 characters), Play, **Play Online (hidden)**, Settings, Shop, Upgrade Stats, Tutorial, Leaderboard, In-App | login, profile, wallet |
| Settings | music, sound; hidden: difficulty, server region | – |
| Game | top-10 list, own name and score, health bar, exp bar with level, two joysticks, 8 stat bars with plus buttons, free points, 4 class buttons, 4 buff buttons, stars | room protocol (`realtime-and-rooms.md`) |
| Game over | score, best score, "new high score", restart, home, rate, share, free gems, revive | `LifeEnd` of the game socket (`game-protocol.md` §5.2); the server stores the result (`ResultRecorded`) |
| Shop selection | Classic / Awesome / Stylish, each with "% owned" | catalog, inventory |
| Shop | 3 columns of skins with price and lock, gem balance | catalog, purchase |
| Upgrade Stats | 8 rows with price, stars, "max stats" offer | cannon features (`progression.md` §4) |
| In-App | 10 store products (§7) | our payment API |
| Tutorial | How To Play, Upgrades Tree, Buffs Info | class data |
| Connecting / popups | connecting, update required, server down, error, video offer | error codes of our API |
| Online only | ping in ms, "Protected" text over the tank | ping message, protection flag |

Missing completely, to be built new: login and registration, lobby, friends, chat and emotes, guild, quests, news, reward
boxes, equipment slots, mode selection, team scores, minimap.

Names on the stat bars, in order: Health, Heal, Speed, Body Damage, Damage, Attack Speed, Bullet Speed, Bullet Penetration.
This order differs from the order in the code (`UpgradeType`); the server uses the code's order (`progression.md` §2.2).

## 3. Skins

50 skins in three groups. A skin **replaces the whole body**: one slot, either a body or a "hat with body". The cannon always
keeps its own look. The hit size is the same for all skins.

| Price (gems) | Classic (15) | Legendary, shown as "Awesome" (20) | Hats, shown as "Stylish" (15) |
|---|---|---|---|
| free | Default | | |
| 100 | Blue, Black | | |
| 150 | | Acorn, Lemon | Army1, Modern1, Moden2, OldStyle |
| 200 | BlueTexture, PurpleTexture ◦ | Garlic, Apple, Onion | Cap, Army2 |
| 250 | Spiky, Steam, BlackSmoke, PurpleFireworks, Fire | Orange, Pumpkin, Tomato | Captain, Style |
| 300 | Flames, Exhaust | Hambuger, HamEgg, IceCream, Can, Wheel | Old, MafiaBrown, MafiaGrey, Cartoon |
| 350 | Phoenix ◦, Lightning, PurpleParticle | Moon ●, Ball ●, Volleyball ●, Football ● | |
| 400 | | Top, Drum, Ufo | HipHop, Star, Magic |
| **All** | **3,500** | **5,750** | **3,900** |

How the body moves: no mark = the whole tank turns with the aim · ◦ = only the cannon turns · ● = the body rolls like a ball.

- The **id is the key everywhere**: saved data, the model under `Mesh/Bodies/<id>`, the old network field `BODY.NAME`. Hat ids
  start with `Hat_`. Keep the ids, also the misspelled ones (`Hambuger`, `Hat_Moden2`), and show a corrected name.
- An unknown id shows the Default body, so an old client survives a new skin.
- In our shop they're one category, `SKIN`, with one slot (`economy-and-shop.md` §4). In the protocol a look is its item code
  (`SKIN_<id>`: `str skin` of `RosterAdd`, `game-protocol.md` §5.1).
- **The client has no cannon styles and no avatar pictures.** For the start (D55), the 50 skin pictures of
  the shop are our avatars, and the cannon shapes are new colours and materials on the existing cannon. Real new shapes can follow.

## 4. Colours

| Object | Colour | Object | Colour |
|---|---|---|---|
| Default tank body | `#815C85` | Cube | `#F2D145` yellow |
| Cannon | `#FFFFFF`, drawn grey by the texture | Pyramid | `#FF0000` red |
| Bullet | `#FF0000` red | IcoSphere | `#F237B7` pink |
| Drone | `#E83838` red | Gem | `#A73691` purple |
| Floor | `#CECECE` with a hexagon pattern | Wall | `#E674FF` |

AI tanks without a skin get one of 10 colours: `#815C85`, `#00FFCA`, `#13FF00`, `#FFD800`, `#000000`, `#FF4545`, `#456DFF`,
`#2B5445`, `#808080`, `#F544FF`.

**No team colours.** The game had no team mode. All bullets are red, for friends and enemies. Only plain bodies can be
recoloured; most skins have a picture texture that would look wrong. For team modes we need a marker that works with
every skin (D65): a coloured **ring under the tank**, and the team colour for name, health bar, bullets and drones.

| Team | Blue | Red | Green | Purple |
|---|---|---|---|---|
| Colour **(default)** | `#456DFF` | `#FF4545` | `#2FBF4A` | `#9B4DFF` |

In FFA there's no ring: your own bullets are blue, all others red. Then everybody can see at once which bullets are dangerous.

## 5. Effects

| Effect | When | Details |
|---|---|---|
| Explosion | a tank dies | 7 objects, a random free one |
| Shape break | a shape is destroyed | 6 objects; yellow, red or magenta by shape |
| Gem | a gem is collected | 5 objects |
| Protection | spawn protection | particles and the text "Protected" |
| Buff | after the choice | one particle effect per buff, visible to others too |

If all objects are busy, the oldest effects are cut off. In a fight with 20 players that will happen often. Make 2–3 times
more.

## 6. Sounds

| File | Length | Volume | Played when |
|---|---|---|---|
| `BackGround.ogg` | 89 s, loop | 0.2 | always; own on/off setting |
| `Shoot.ogg`, `Shoot2.ogg` | 0.1 s | 1 | own shot, alternating. AI tanks: in 3D, quiet from 10 u on |
| `Shape.ogg` | 0.02 s | 0.5 | shape destroyed |
| `Impact.ogg` | 0.25 s | 1 | body contact, at most every 0.5 s |
| `Lose2.ogg` | 1.3 s | 1 | a visible tank dies |
| `Upgrade.ogg` | 2 s | 0.5 | skill point, class or buff chosen |
| `PlayerSelect.ogg` | 1.1 s | 1 | skin selected; also when a gem is collected (a bug) |
| `PlayerBuy.ogg`, `PlayerCancel.ogg` | 0.9 s, 0.2 s | 1 | bought / not enough gems |
| `MenuClick.ogg` | 0.15 s | 0.5 | every menu button |
| `Consumable.ogg` | 1 s | 1 | never (bug); meant for gems |

## 7. Saved data, store products, statistics

Everything is in `PlayerPrefs` on the phone, readable and changeable by the user. New place in our system:

| Saved keys | Content | Moves to |
|---|---|---|
| `Consumables` | gem balance | `wallet` |
| one key per skin, `Locked…Players` | owned skins | `inventory` |
| `SelectedPlayer_Name` | selected skin | `loadout` |
| `HealthLvL`, `DamageLvL` … (8), `AreStatsMaxed` | shop stat upgrades | `player_feature` |
| `PlayerName` | display name | account profile |
| `BestScoreRANKED`, `BestScoreMP` … (4) | best scores | ranking-service |
| `CanShowAds` | "no ads" bought | not needed, we have no ads (D64) |
| music, sound, tutorial seen, popup settings | device settings | **stay on the phone** |
| `ServerRegion`, `Difficutly` | region, difficulty | dropped |

**Store products**: `noads`, `unlockall`, `unlockallclassic`, `unlockallmodels`, `unlockallhats`, `unlockall.offer`,
`gempack_1200`, `gempack_3000`, `gempack_8000`, `maxstats`. The phone adds the goods itself after a purchase, without a check
by a server. With our payment API the server adds them (D30).

**Statistics events** (Unity Analytics): play online, play offline, share, rate, videos watched, popup answers. If we want such
numbers, log them in our services.

## 8. Work list for our client

| # | Change | Why |
|---|---|---|
| 1 | Switch the online button on and replace `ConnectionScreen`, `MessageHandler`, `MultiplayerController`, `NetworkUtils` with our C# library (`csharp-client.md`, built in Phase 7). It already has every REST call, the tokens and their refresh, the lobby socket with its reconnect, and the game socket with every message. The game still calls `Poll` of both sockets every frame, sends an input every step, draws, and predicts its own tank (#3) | online is hidden, SmartFox is removed |
| 2 | `MultiplayerScene` becomes the only game scene. Remove the single-player start from `MainScene`, or keep it as offline training | server authority (D5) |
| 3 | The own tank uses the movement formula of `movement-and-physics.md` §10, written in C# in the game with the Java code as the reference (the library doesn't simulate). Remove damage, death, exp and level decisions | server decides |
| 4 | Login, lobby and all screens from §2 that don't exist. Their calls and pushes are in the library (`TanioApi`, `LobbyConnection`); the screens are new work | new features |
| 5 | Shop, wallet, upgrades and skins read from the API; delete the `PlayerPrefs` keys of §7 | cheating, change of phone |
| 6 | Team marker | §4 |
| 7 | Sound for other players' shots, in 3D like the AI tanks | they're silent online |
| 8 | Don't end the game when the app goes to the background; reconnect instead. The lobby socket reconnects by itself. After `GameClosed` with `Lost` the tank waits 30 s: the game calls `POST /play` again and makes a new `GameConnection` (`csharp-client.md` §6) | phones |
| 9 | Remove the test keys L, M, O, F | cheating |
| 10 | Free list for bullets, more effect objects, shapes drawn from the server's list | performance with 20 tanks |
| 11 | Remove the unused plugins of §1 | Unity 2019, smaller app |
