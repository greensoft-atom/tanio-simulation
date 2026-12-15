# Open Questions

Each question has a **proposed default**. Work goes ahead on the default unless you answer
otherwise. Answered questions move to `decisions.md`; your original words are kept in
`requirements-log.md`.

## Q1. Shop items: answered (R7 → D31)

## Q2. Currency and real money: answered (R7 → D29, D30)

## Q3. How strong may persistent upgrades be in combat? (partly answered)

R7 says persistent upgrades **do** affect combat: cannon features are upgraded with gems, and high
spenders get "more stats increase" (D28, D36). What's still open is **how much**.
- Default: feature levels give +2 % per level (max +20 %), VIP up to +5 %, and **all persistent
  bonuses together are capped at +25 %** per stat (`progression.md` §4.2). Matchmaking prefers
  rooms with a similar average level.
- Tell me if you want a different cap, or no cap.

## Q4. Docker as a RHEL 9 test environment (your new proposal)

I recommend it as a **deployment rehearsal**, while daily development stays native (faster, already
working). See `build-and-offline.md` §6. To proceed I need:
- **Approval to install Docker Engine** on this dev server. It's a system-wide install (apt
  package + daemon), unlike everything so far, which lives inside the project directory.
- **The CPU architecture of the production RHEL 9 server** (`uname -m`: x86_64 or aarch64).
- Base image: **UBI 9** (Red Hat's own, freely redistributable, limited package repos) or
  **Rocky Linux 9** (RHEL-compatible, full repos)? Default: UBI 9 init.
- MySQL: in its own container (official `mysql:8.0.28` image, default) or inside the RHEL 9 container?

## Q5. Production hosting

- How many machines and what specs? Is MySQL on a separate host? Is a MySQL replica wanted?
- Default: 1 app host (8 cores / 16 GB) + 1 MySQL host, nightly dumps + binlog.

## Q6. Modes and seasons

- Launch with all 6 modes (Sandbox was removed, D26), or FFA + 2 Teams first and the others later?
  Default: **FFA + 2 Teams first.** Guild modes come later (Q20).
- Server bots to fill rooms with few players? Default: off, but supported.
- Season length for leaderboards? Default: 4 weeks.

## Q7. "Multiple online games"

Should the platform (identity, player, lobby, ranking) serve **several game titles** later? If yes,
we add `game_id` to catalog, leaderboards, results and presence now (cheap now, expensive later).
Default: a single title.

## Q8. Names and languages

- Login `username` is unique and private; the displayed `nickname` may repeat, shown as
  `nickname#1234`. OK?
- Languages for quick-chat phrases and catalog texts? Default: English + Korean.

## Q9. Code conventions

Default: groupId and base package `io.tanio`; Spring Data JPA + Lombok; DTOs as separate request and
response classes; English in code and docs. Change anything?

## Q10. Production nginx build

Please send the output of `nginx -V` from the production server. It shows the exact modules and
paths, so the shared config in `deploy/nginx/` only uses directives your build supports (for
example `ssl`, `http_v2`, `realip`, `limit_req`, gzip). Default: the standard module set, as used in
the dev build.

## Q11. Keep the temporary party as well as the guild?

A party is a temporary group of 2–4 players (friends or guild members) formed in the lobby so they
enter **the same room and team** together. It isn't stored and disappears on logout
(`requirements-log.md`, answer to R7). The guild (D27) is the persisted team.
- Default: **keep the party** as the way to queue together; a guild can't do this alone, because a
  guild may have up to 50 members and a team in a room has 5–10 seats.
- Guild vs guild matches don't need a party: the guild forms a squad of 5 or 10 (`guild-battles.md` §3).
  The party question is only about the normal modes.

## Q12. Tank classes: what does "choose a new tank class every 15 levels" unlock?

The client evolves the tank **inside a match** at battle levels 15/30/45 (like diep.io); that's
kept. For the **player** level, I propose (`progression.md` §4.3):
- Simple plus the 4 tier-1 classes are open to everyone.
- At player levels 15, 30, 45, 60, 75, 90 the player picks one class to **unlock for good**
  (parent first). Classes can also be bought with gems.
- In a match, you can evolve only into unlocked classes.
- Alternative: no account-level unlocks; every class is open in every match (pure diep.io).

## Q13. Progression and economy numbers

All are seed data and easy to change; please confirm or correct the defaults:
- Player level max **100**; exp to next level = 100 + 40 × (level − 1); grade = 1 + (level − 1) / 5 → grades 1–20.
- Cannon features: **8** (the client's 8 stats); feature level 0–10; level n needs 1 feature point +
  grade ≥ n + gems (100 … 2,850 blue, or 1/10 in red).
- Conversion **1 red = 10 blue**, one way.
- VIP: points = gems spent (red counts ×10); 5 VIP levels; lifetime, no decay.
- Does a player ever lose levels or features (e.g. a paid respec)? Default: no.

## Q14. What exactly are "cannon shape" and "avatar"?

- **Cannon shape**: a visual style of the cannon/turret only (no stat change)? Or is it the tank
  class itself (gameplay)? Default: **cosmetic only**; tank classes are separate (D28).
- **Avatar**: a picture/icon shown in leaderboards, player lists and chat? Or the tank body skin in
  the arena? Default: **picture/icon**.
- The original client also has **50 skins**: 15 classic, 20 legendary, 15 hats (bought with gems, 100–400,
  `client-assets.md` §3). Keep them as an extra cosmetic category? Default: **yes, keep**, priced in blue.
- The client has **no art** for cannon styles or avatars, so both need new pictures and models. Default for the start: the
  50 skin pictures of the old shop are the first avatars. Who makes the cannon shapes?

## Q15. Our payment API

To replace the stub I need: how the client gets the payment page or SDK, what we send (order id,
amount, currency), how we verify (a verify endpoint? a signed server-to-server callback?), the
currencies used, and how refunds or chargebacks are reported. Until then the stub always
returns success (dev only; it's disabled in production config).

## Q16. Guild rules

Defaults in `guild.md`: creation costs level 10 + 500 blue; up to 2 vices; member cap 20 → 50 with
guild level; 24 h cooldown after leaving; treasury in **blue gems only**; guild income per won
team match = 20 blue per guild member on the winning team + 1 per kill; only the **leader**
distributes, and only to members of ≥ 24 h. Should vices also distribute? Should red gems ever go
into the treasury?

## Q17. Equipment numbers

Defaults in `economy-and-shop.md` §4.1: Level Up +3 battle levels once per life; Mine 60 dmg, 2
active, 90 s; Camouflage 20 s, breaks when firing/hit; Detection Scope 25 s, 45 u radius; 4 loadout
slots. Are mines visible to teammates? (Default: yes.) Is equipment usable in all modes? (Default: yes.)

## Q18. Game day, birthday, daily login

- Time zone of the daily reset (quests, daily login): default **UTC**. Is the audience mostly in
  one country (e.g. KST, UTC+9)?
- Birthday: we store only month and day, set once. OK?
- Daily login: 7-day cycle; a missed day does **not** reset the cycle. OK?

## Q19. Admin tool

News, campaigns, quests, catalog, bans and wallet fixes need an admin interface. Default for v1:
the admin REST API used through Swagger UI or curl (IP allow-list, audited). Do you want a small
web admin page (served by nginx, plain HTML + JS) in a later phase?

## Q20. Guild battles and contests

R8 asks for guild vs guild, guild based matches and contests. My proposal is in `guild-battles.md`. Please
confirm or correct:
- **Formats**: Ranked Guild War 5 v 5, Guild Challenge up to 10 v 10, Guild Clash with 4 guilds × 5.
  Is 10 v 10 big enough? Larger wars need a bigger room or several rooms per war.
- **Contests**: season, points event, knockout tournament. Also contests for **single players**?
  Default: guilds only.
- **Fairness**: do paid upgrades (cannon features, VIP) count in guild matches? Default: yes, capped at
  +25 %, and each contest can switch them off.
- **Prizes**: to the treasury in blue gems, distributed by the leader, plus an optional reward box per
  player. Should top guilds also win red gems or exclusive avatars and cannon shapes? Default: blue only.
- **Order**: Guild War and Guild Clash with the other modes (Phase 4), contests after that (Phase 5). OK?

## Q21. Balance of the tank classes

The analysis in `tank-classes.md` found some odd points in the original game. Default: **keep the original
numbers for the first version** (only the unreachable Hexa Guard is fixed) and tune after playtests.
- Attacker (tier 2) has more damage straight ahead than both classes it upgrades to. Keep?
- Double Smash fires 30° left and right and can't hit straight ahead. Keep?
- Bullet range: should a bullet end after 60 units, about the far edge of the screen (default), or fly the full 5 s?

## Q22. Shapes in the arena

- **How many?** I raised the default from 200 to **400 per room**. The old number was based on a wrong reading of the
  original game, which has 1,000 shapes on its 500 × 500 single-player map. More shapes = faster leveling. OK?
- **Standing still or drifting?** In the original multiplayer they stood still; in single-player they drifted slowly.
  Default: standing still, which costs no traffic.

## Q23. Revive and ads

In the original, a dead player could watch a video and go on with the **same level, class and points**, once per run. Videos
also gave 10–40 gems, and full-screen ads came after every second death (`client-code-flows.md` §4).
- **Revive**: keep it? Default: **not in version 1**. Possible later: revive for red gems or as equipment, once per life,
  never in guild matches.
- **Ads**: do you want ads in our game? Default: **no ads**. Income comes from gems and VIP.

## Q24. Team colours

The original had no teams, so it can't show them: all bullets are red, and most skins can't be recoloured
(`client-assets.md` §4). Default: a coloured **ring under the tank**, and the team colour for name, health bar, bullets and
drones. Skins stay as they are. OK?
