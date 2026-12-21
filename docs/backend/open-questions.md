# Open Questions

**Q1–Q33 are answered; Q34–Q36 wait for the owner (§3).** Q1 and Q2 were answered by the owner (R7). Q3–Q24 were
answered by the assistant on the owner's request (R12), with reasonable defaults. Q25–Q33 were answered or confirmed by the owner (R15, R16). To change an
answer, just say which one: it gets a new entry in `decisions.md`, and the docs are updated. **Bold** = different from the
earlier proposal.

## 1. Answers

| Q | Question | Answer | Decision |
|---|---|---|---|
| Q1 | What does the shop sell? | Exp boxes, cannon shapes, avatars, equipment, packages | D31 |
| Q2 | Currency and real money? | Blue and red gems, our own payment API | D29, D30 |
| Q3 | How strong are persistent upgrades in combat? | At most +25 % per stat, all bonuses together; similar player levels are matched first | D44 |
| Q4 | Docker as a RHEL 9 test environment? | Yes, as a rehearsal in Phase 3: UBI 9 + official MySQL 8.0.28 image. Not installed yet | D45 |
| Q5 | Production machines? | 1 app host (8 cores, 16 GB) + 1 MySQL host (4 cores, 16 GB); nightly backup; no replica in v1 | D46 |
| Q6 | Which modes first? Bots? Seasons? | FFA + 2 Teams first; **bots on in rooms with few players**, marked as bots; 4-week seasons | D47 |
| Q7 | Several game titles? | No, one title | D48 |
| Q8 | Names and languages? | Private username, `nickname#1234`; English + Korean | D49 |
| Q9 | Code conventions? | `io.tanio`, Spring Data JPA + Lombok, separate request and response DTOs, English | D50 |
| Q10 | nginx modules in production? | Only standard modules + `ssl`; the deploy script checks them | D51 |
| Q11 | Keep the party as well as the guild? | Yes, 2–4 players, temporary | D52 |
| Q12 | What does the class choice every 15 levels unlock? | One class for good, usable in every match from then on; **one choice as a start gift** | D53 |
| Q13 | Progression and economy numbers? | Confirmed as proposed; nothing is ever lost; no respec in v1 | D54 |
| Q14 | What are cannon shape and avatar? | Cannon shape = look of the cannon only; avatar = picture; the 50 skins stay | D55 |
| Q15 | How does our payment API work? | Our own contract: order, payment page, signed callback, check call | D56 |
| Q16 | Guild rules? | Confirmed; only the leader distributes; blue gems only; **2,000 blue per day limit for normal modes** | D57 |
| Q17 | Equipment numbers? | Confirmed; all modes; teammates see mines; **a mine takes 30 % of max health** | D58 |
| Q18 | Game day, birthday, daily login? | UTC; month and day, set once; a missed day doesn't reset the cycle | D59 |
| Q19 | Admin tool? | Swagger UI or curl first, small web page in Phase 4 | D60 |
| Q20 | Guild battles and contests? | Formats confirmed; guilds only; blue prizes; **tournaments with equal stats** | D61 |
| Q21 | Balance of the tank classes? | Original numbers, tune after playtests; **bullet range grows with the view of the class** | D62 |
| Q22 | Shapes in the arena? | 400 per room, standing still | D63 |
| Q23 | Revive and ads? | Neither in v1 | D64 |
| Q24 | Team colours? | Ring under the tank; team colour for name, health bar, bullets and drones | D65 |
| Q25 | "Every fifteen levels, you get to choose a new tank class": battle level, player level, or both? | Both | D74 |
| Q26 | Do the cannon features have a grade as well as a level? | Cannon level 0–80 and 0–5 stars, only for show, no real power | D75 |
| Q27 | What does a player level-up give? | Four level-ups give a point, the fifth gives a new grade and a gem gift (50 × grade blue) | D78 |
| Q28 | Does the Penetration feature count when bullets hit bullets? | No | D76 |
| Q29 | Is it fine that level and features can be bought completely? | Yes for now, but changeable in tables or config | D77 |
| Q30 | When does a feature level open? | Level n at grade 2n − 1: one more every 10 player levels | D79 |
| Q31 | What does a feature level cost? | Level n costs n × 100 blue or n × 10 red, 44,000 blue for all | D80 |
| Q32 | How fast do players level up? | +80 exp per level: level 100 after about 143 days with 1 hour per day. Daily quests also give 100 exp each | D81 |
| Q33 | What is a gem in the arena worth? | 5 blue, about 300 per hour; the limit of 300 per day stays | D82 |

## 2. Facts only the owner can give

These are facts, not design choices. None of them stops the work now; the last column shows when each one is needed.

| # | What | Assumed until then | Needed before |
|---|---|---|---|
| 1 | Output of `uname -m` and `nginx -V` on the production server | x86_64, standard modules + `ssl` | the first deployment (Phase 3) |
| 2 | OK to install Docker Engine on the dev server (system-wide) | not installed | the rehearsal (Phase 3) |
| 3 | Documentation of the real payment API | our contract (D56) with the dev stub | selling gems. In production nobody can buy gems until this is connected |
| 4 | Country of most players, and the currencies to sell in | UTC, USD | launch |
| 5 | Who makes new art: more cannon shapes, team bases, bot and VIP icons | recolours of the existing models | Phase 3 (bases), later for the rest |

## 3. Waiting for an answer

| Q | Question | Proposal |
|---|---|---|
| Q34 | Should a drone do damage only when it enters a target, or again and again while it touches? | Only when it enters, as in the original (`tank-classes.md` §6.2). It rewards moving the drones. If the classes are too weak in playtests, add a repeated hit |
| Q35 | Drones live long. Do they keep the stats of the moment they appear, like bullets (D87)? | Speed and damage follow the owner's current stats, so a new point helps at once. Penetration is fixed when the drone appears. This is the original behaviour |
| Q36 | Do we send the position of every drone 20 times per second, as planned in `realtime-and-rooms.md` §2? | No: only which drones are alive, when it changes (10 or 14 bits). The client already gets the aim and can move the drones with the same formula. The server decides the hits |
