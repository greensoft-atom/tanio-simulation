# Open Questions

Each question has a **proposed default**. Work goes ahead on the default unless you answer
otherwise. Answered questions move to `decisions.md`.

## Q1. Shop items: what exactly are they? (still open)

- **cannon**: a tank weapon type you own and upgrade (features: damage, reload, bullet speed,
  penetration, …)? Or a cosmetic barrel skin?
- **avatar**: the tank body/model (the original client's "bodies": classic, legendary)? Or a
  profile picture?
- **cannon shape**: a visual barrel style?
- **experience points box**: player-exp bonus (account progression), or an in-match boost
  (start at a higher level / +X % exp for one life)?

Default: cannon = an owned, upgradeable weapon type that sets the starting tank class and gives small
stat bonuses (see Q3); avatar = tank body (cosmetic); cannon shape = barrel cosmetic; exp box =
+50 % match exp for one match.

## Q2. Currency and real money

- One currency (gems, earned in matches) or two (soft gems + premium crystals)?
- Selling currency for real money (Google Play / App Store) needs server-side receipt verification
  and outbound internet from player-service.
- Default: one currency (gems); real-money purchases designed but disabled.

## Q3. How strong may persistent upgrades be in combat?

Cannon feature upgrades (D19) make long-time or paying players stronger than new players in the
same room.
- Default: **cap all persistent bonuses at +10 % per stat**. Matchmaking prefers rooms with a
  similar average "power rating". Sandbox ignores bonuses.
- Alternative: persistent upgrades are cosmetic or prestige only (pure skill, like diep.io).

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

- Launch with all 7 modes, or FFA + 2 Teams first and the others later? Default: **FFA + 2 Teams first.**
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
