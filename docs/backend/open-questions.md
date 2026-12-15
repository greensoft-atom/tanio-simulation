# Open Questions

**Q1–Q24 are answered. Q25–Q29 (grade, level, stats) wait for the owner, see §3.** Q1 and Q2 were answered by the owner (R7). Q3–Q24 were answered by the assistant on
the owner's request (R12), with reasonable defaults. To change an answer, just say which one: it gets a new entry in
`decisions.md`, and the docs are updated. **Bold** = different from the earlier proposal.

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

## 2. Facts only the owner can give

These are facts, not design choices. None of them stops the work now; the last column shows when each one is needed.

| # | What | Assumed until then | Needed before |
|---|---|---|---|
| 1 | Output of `uname -m` and `nginx -V` on the production server | x86_64, standard modules + `ssl` | the first deployment (Phase 3) |
| 2 | OK to install Docker Engine on the dev server (system-wide) | not installed | the rehearsal (Phase 3) |
| 3 | Documentation of the real payment API | our contract (D56) with the dev stub | selling gems. In production nobody can buy gems until this is connected |
| 4 | Country of most players, and the currencies to sell in | UTC, USD | launch |
| 5 | Who makes new art: more cannon shapes, team bases, bot and VIP icons | recolours of the existing models | Phase 3 (bases), later for the rest |

## 3. In discussion: grade, level and stats (R14)

Found while comparing the owner's words in R7 with the guide `diep_web.md` and the client. The proposals aren't decided.

| Q | Question | Why it's open | Proposal |
|---|---|---|---|
| Q25 | "Every fifteen levels, you get to choose a new tank class": the level in the battle, the player level, or both? | R7 uses almost the same sentence as the guide, and the guide means the battle level. The class locks on the account (D53) were added by the assistant | keep both: it's a long-term goal, and the first brief lists "cannon" as a shop item |
| Q26 | Do the cannon features have a **grade** as well as a level? | R7: gems "can be used to upgrade cannon features grades and level". The design has only feature levels 0–10. The stars over the tank (original client) are in our protocol, but have no rule | feature level 0–10 as now; cannon level = sum of the 8 feature levels (0–80); cannon grade = one star per 16 levels (0–5 stars), only for show |
| Q27 | What are grades 11–20 good for? | Features need only grades 1–10. All 80 feature points are there at player level 81, so the last 19 points have no use. Level rewards are mentioned in the design, but have no amounts | each new grade gives 50 × grade blue gems (10,450 in total); from level 82 on, a level-up gives 100 blue instead of a point |
| Q28 | Should the Penetration feature count when bullets hit bullets? | There the stronger bullet wins and the equal one is destroyed. So one feature level (+2 %, 100 blue) already beats every equal opponent's bullet | no: between bullets, use penetration without the persistent bonus |
| Q29 | Is it fine that level and features can be bought completely? | Level 100 with exp boxes costs about 44,000 blue (44 USD), all features 95,400 blue (95 USD) | yes, because of the +25 % cap (D44), but watch it in the first public test |
