# Economy: Gems, Wallet, Payment, Shop, Equipment, VIP

Status: **v1.7** (2026-12-25, R43), all built. Implements D29–D32, D36, D38, D54–D56, D58, D77, D80–D82, D97, D100, D101, D103,
D104 and D143 (requirements R7, R12, R15, R16). **In the code**: wallet, ledger, converting and VIP points (§1, §2, §7), payment
(§3) with the test gateway (the real payment API comes when it is chosen), shop, inventory and loadout (§4, §5). Equipment in
battle (§4.1) is built in step 3d (D143, D152).
Gem flow as a diagram: `progression-diagrams.md` §7. Service: `player-service`, modules `wallet`, `shop` and `payment`, schema
`tanio_player`. Numbers marked **(default)** are starting values in seed data; they can be changed without code changes.

## 1. Currencies

| | **Blue gem** | **Red gem** |
|---|---|---|
| Bought with real money | yes (cheaper packs) | yes (more expensive) |
| Earned in game | yes: gem pickups in rooms, quests, rewards, gem gifts for new grades, guild payouts | no (only admin grants or special events) |
| Converted | ← from red | → into blue, one way, at a fixed rate (default **1 red = 10 blue**, D54) |
| Spent on | items priced in blue, feature upgrades | items priced in red, feature upgrades, conversion |

- Every shop offer has a **price in blue, in red, or in both** (`price_blue`, `price_red`, each
  nullable, at least one set). When both are set, the client sends the chosen currency.
- The server never converts on its own during a purchase. If a player has only red gems for a
  blue-only item, they convert first: that's an explicit request with its own ledger rows.
- The rate is the setting `convert.red-to-blue`; 0 switches converting off. The client sends the blue amount that the player saw
  (`expectedBlue`). If an admin changed the rate in the meantime, nothing happens and the page shows the new rate.

## 2. Wallet and ledger

- `wallet(account_id, currency BLUE|RED, balance)`: one row per currency.
- Every change writes `wallet_tx(account_id, currency, delta, balance_after, reason, ref_id)`. Reasons:
  `PAYMENT`, `PURCHASE`, `CONVERT`, `FEATURE_UPGRADE`,
  `MATCH_PICKUP`, `QUEST`, `REWARD`, `LEVEL_REWARD`, `GUILD_PAYOUT`, `GUILD_CREATE`, `PAYMENT_REVERSAL`, `ADMIN`.
- `GUILD_CREATE` (step 3e): the fee of a new guild, 500 blue, taken by `POST /internal/players/{id}/guild-fee` of the lobby with
  the guild id as `ref_id`, once per guild; spent gems, so it gives VIP points (§7). The steps: `guild.md` §7.1, `database.md` §5.
- Every transaction locks the player row first (`database.md` §5), then reads the balance, checks it and writes it. Too few gems →
  `SHOP_INSUFFICIENT_FUNDS`. No lost updates, and no negative balance except after a refund (§3).
- A repeated request (same `Idempotency-Key`) returns the first answer (`idempotent_request`). In addition, the unique key
  `(account_id, reason, ref_id, currency)` makes it impossible to book the same thing twice (`database-schema.md` §4.2).
- In-room gem pickups are credited in blue from the life result: **1 gem in the arena = 5 blue** (setting `pickup.blue-per-gem`,
  D82), at most 300 blue per game day (setting `pickup.daily-cap-blue`), so 60 gems. The result carries the number of gems;
  player-service calculates the blue amount.

## 3. Payment (our own payment API, R7)

We implement only our side: create an order, and when the payment API says it was paid, give the gems exactly once. The payment
API is behind the interface `PaymentGateway`; today there's a test version that pays every order without money. The contract below
is ours (D56). If the real API looks different, only one new class in `payment/infra` is needed.

```
1. Client → POST /api/v1/payments/orders {productId}           (productId = a gem pack in payment_product)
   player-service: payment_order(…, status CREATED), then PaymentGateway.start(order)
   ← {order, paymentUrl}
2. Client opens paymentUrl in the browser; the player pays there (outside this backend)
3. Payment API → POST /api/v1/payments/callback                (server to server, signed)
   {orderId, paymentTxId, status: PAID|FAILED|REFUNDED, amountMinor, realCurrency, occurredAt}
   ← {outcome}
4. Client → POST /api/v1/payments/orders/{orderId}/confirm     (when the player comes back to the game)
   not paid yet → PaymentGateway.verify(order) asks the payment API
   ← {order, wallet}
5. Job payment-verify, every minute: asks about every order that is open for more than 2 min; closes it after 30 min
```

**In the code**: everything of this section. The module `payment`: `PaymentService` (packs, order, confirm, job), `PaymentCallbacks`
(signature), `PaymentRecorder` (the only class that changes the status of an order and so gives or takes gems), `PaymentGateway` with
`StubPaymentGateway` and `NoPaymentGateway`. The HTTP calls to the payment API are made outside a transaction; what they return is
booked in one transaction: lock the player, read the order, change it, gems and history row, store the message.

**Status of an order**

| Status | Meaning | Gems |
|---|---|---|
| `CREATED` | waiting for the payment | no |
| `PAID` | paid, the gems are given | yes |
| `FAILED` | the payment API says it failed. A later payment still counts | no |
| `EXPIRED` | nothing came within 30 min. A later payment still counts | no |
| `REVIEW` | paid, but another amount or currency than the price. An admin decides (`administration.md` §4.3) | no |
| `REFUSED` | an admin closed a `REVIEW` order (the money goes back in the payment system), or a refund came before any gems | no |
| `REVERSED` | refunded: the money went back, and the gems were taken back | taken back |

**What a message of the payment API changes** (the outcome is stored with the message in `payment_event`):

| Message | Order is … | Outcome |
|---|---|---|
| PAID, right amount | `CREATED`, `FAILED`, `EXPIRED` | `CREDITED`: order `PAID`, gems given |
| PAID, other amount or currency | `CREATED`, `FAILED`, `EXPIRED` | `WRONG_AMOUNT`: order `REVIEW`, no gems |
| PAID with the same payment id | `PAID`, `REVIEW`, `REFUSED`, `REVERSED` | `ALREADY_DONE` |
| PAID with another payment id | `PAID`, `REVIEW`, `REFUSED`, `REVERSED` | `PAID_TWICE`: nothing. An admin pays the second payment back |
| PAID with a payment id that paid another order | `CREATED`, `FAILED`, `EXPIRED` | `TX_ID_USED`: nothing |
| FAILED | `CREATED` · other | `FAILED` · `IGNORED` |
| REFUNDED of the payment that paid it | `PAID` · `REVERSED`, `REFUSED` | `REVERSED`: gems taken back · `ALREADY_DONE` |
| REFUNDED before any gems | `CREATED`, `FAILED`, `EXPIRED`; `REVIEW` of this payment | `CLOSED_BY_REFUND`: order `REFUSED` for good (D189) |
| REFUNDED of another payment | `PAID`, `REVIEW`, `REFUSED`, `REVERSED` | `IGNORED` |
| anything | there's no such order | `UNKNOWN_ORDER`, stored without an order |

`PAID_TWICE`, `TX_ID_USED` and `UNKNOWN_ORDER` are errors in the log and are counted by the nightly check (`database.md` §11).

- **Signature**: headers `X-Timestamp` (seconds since 1970) and `X-Signature` = HMAC-SHA256 over `timestamp + "." + body`, as hex,
  with the secret `tanio.payment.callback-secret` from `/etc/tanio`. A wrong signature or a timestamp more than 5 min away is refused
  (401) and isn't stored. nginx can also limit this path to the IPs of the payment API.
- **Every signed callback is stored**, also one that changes nothing. An answer to our own question is stored only if it isn't
  "nothing yet", otherwise the job would write a row every minute.
- **Lost callbacks**: the job asks again; confirm asks when the player comes back. Callback, confirm and job lock the same player
  row, so a payment is booked once, whoever comes first.
- **Amounts** come from `payment_product` on the server, never from the client. Gems and price are copied into the order when it is
  created, so a later change of the pack doesn't matter.
- **Refund** → the gems are taken back, also if the player has spent them. The balance may become negative; then the player can't
  buy anything until it is 0 or more.
- At most 5 open orders per player (`PAYMENT_TOO_MANY_ORDERS`), against a client that makes orders without end.
- Buying gems gives no VIP points; spending them does (§7).

**Settings**

| Where | Name | Meaning |
|---|---|---|
| `tanio.properties` | `tanio.payment.gateway` | `none`: nobody can buy gems (the default). `stub`: test payments without money, only with `tanio.environment=dev` (D104). Later the real API |
| `tanio.properties` | `tanio.payment.callback-secret` | from the payment provider. Empty: every callback is refused |
| `application.yml` | `tanio.payment.*` | order lifetime 30 min, the job every minute for orders older than 2 min, 100 per run, 5 open orders, callbacks 5 min |
| table `setting` | `payment.enabled` | 0 = an admin stopped new orders, for example during a problem with the payment API. Payments that arrive are still booked |

- **The test payment** (`stub`): `paymentUrl` is `stub:order/<id>`, there's no page. The client calls confirm, and the order is paid.
- Gem packs **(default, USD)**. Buying blue directly is always cheaper than buying red and converting it:

| Blue pack | 1,200 | 3,000 | 8,000 | Red pack | 100 | 300 | 1,000 |
|---|---|---|---|---|---|---|---|
| Price | 1.99 | 3.99 | 7.99 | Price | 1.99 | 4.99 | 14.99 |

## 4. Shop catalog

Tables `item_def` and `shop_offer`: all columns in `database-schema.md` §4.2. Two rules: the required player level is stored only in
`item_def`, and `price_blue` / `price_red` are the prices that are really paid. `discount_pct` is only the label.

| Category | What it is | Price rule | Use |
|---|---|---|---|
| `EXP_BOX` | several sizes, e.g. Small 500 exp, Medium 2,000, Large 6,000 | per offer | **applied at once on purchase**: player exp += box exp → level-up check (R7) |
| `CANNON_SHAPE` | only the look of the tank's cannon, no effect on stats (D55) | **blue only or red only** per item | owned forever; one is equipped; **can't be bought below `required_level`** (R7) |
| `AVATAR` | player picture shown in leaderboards, player lists, chat, profile card (D55) | blue only or red only | owned forever; one is equipped; `required_level` |
| `EQUIPMENT` | battle consumables: Level Up, Mine, Camouflage Net, Detection Scope | blue, red or both | stackable quantity; put into loadout slots; used in battle |
| `PACKAGE` | "special goods": a discounted box of several items or gems | usually red | opened on purchase; contents go to inventory and wallet |
| `TANK_CLASS` | unlock a tank class (`progression.md` §4.3) | per offer | permanent unlock |
| `SKIN` | the client's 50 looks: 15 classic, 20 legendary, 15 hats (prices 100–400, list in `client-assets.md` §3) | blue | cosmetic, **one slot**: a hat is a complete look, not an extra part (D55) |

**Start catalog (default)**. It needs no new 3D models: the cannon shapes are new colours and materials on the existing
cannon, and the avatars are the 50 skin pictures of the old shop.

| Items | Number | Price | From player level |
|---|---|---|---|
| Cannon shape: standard | 1 | free | 1 |
| Cannon shapes: colours and patterns | 5 | 300, 400, 600, 800, 1,000 blue | 5, 10, 15, 20, 25 |
| Cannon shapes: metal and glow | 4 | 50, 60, 80, 100 red | 15, 25, 35, 45 |
| Avatars: classic skins | 15 | Default free, the others 100 blue | 1 |
| Avatars: legendary skins | 20 | 200 blue | 10 |
| Avatars: hats | 15 | 30 red | 20 |
| Skins | 50 | Default free, the others 100–400 blue (original prices) | 1 |
| Tank classes, tier 2 | 10 | 1,500 blue or 150 red | 10 |
| Tank classes, tier 3 | 16 | 3,000 blue or 300 red | 20 |
| Exp boxes: Small / Medium / Large | 3 | 150 / 500 / 1,300 blue, or 15 / 50 / 130 red | 1 |
| Level Up / Mine / Camouflage Net / Detection Scope | 4 | 100 / 20 / 40 / 30 blue, or 10 / 2 / 4 / 3 red | 1 |

**A purchase** (`POST /api/v1/shop/purchase {offerId, currency, expectedPrice}`) is one transaction. If any step refuses, nothing happens
and nothing is paid. In the code: `ShopService.purchase`.

| Step | What | Refused with |
|---|---|---|
| 1 | lock the player | `AUTH_BANNED` |
| 2 | the offer is enabled and in its time window, and so is its item | `SHOP_OFFER_NOT_FOUND` |
| 3 | `required_level` ≤ player level | `SHOP_LEVEL_TOO_LOW` |
| 4 | the limit per account isn't reached | `SHOP_LIMIT_REACHED` |
| 5 | the player can use it: the look isn't owned, the class is new and its parent is unlocked | `SHOP_ALREADY_OWNED`, `CLASS_…` |
| 6 | exp boxes: the limit of the game day (setting `exp-box.daily-limit`, 0 = no limit, D77) | `SHOP_DAILY_LIMIT` |
| 7 | the offer has a price in this currency, and it's the price that the player saw | `SHOP_WRONG_CURRENCY`, `SHOP_PRICE_CHANGED` |
| 8 | pay: `purchase`, `wallet`, `wallet_tx`, VIP points (§7) | `SHOP_INSUFFICIENT_FUNDS` |
| 9 | get: `RewardService.give`, see below | |

**What happens with an item** is only in `RewardService`. The shop, the admin, quests and reward boxes (daily login, birthday,
campaigns, contests, `liveops.md` §3) use it:

| Category | What the player gets |
|---|---|
| `EQUIPMENT` | the quantity goes into the inventory |
| `CANNON_SHAPE`, `AVATAR`, `SKIN` | one row in the inventory, for ever |
| `TANK_CLASS` | the class is unlocked (`player_tank_class`). It uses no free choice |
| `EXP_BOX` | the exp at once, with level-ups and their gem gifts (`progression.md` §3.2). The box isn't in the inventory |
| `PACKAGE` | opened at once: everything in it, by the rules above |

**The format of a package** (`item_def.attributes`) is the same as for all rewards of the game (`liveops.md` §2.1). Every part is optional:
`{"blue": 500, "exp": 100, "items": [{"code": "MINE", "qty": 5}]}`.

**Checked when the tables are read** (class `Catalog`), so a mistake can't cost a player gems:

- An item: a name in English; an exp box has exp; a tank class exists in `classes.json` and isn't one of the 5 free ones.
- A package: its items exist, none is a package, looks and classes only once, and its `required_level` isn't lower than theirs.
- An offer: at least one price, all above 0; cannon shapes and avatars have only one of the two; a package isn't sold for the same gems
  that are in it; looks, classes and packages have the quantity 1; the end comes after the start.

If a row is wrong at the start, the service doesn't start and names it. Later it keeps the old catalog and writes an ERROR into the log.

**Limited things for sale**: `limit_per_account` counts the rows in `purchase`, for ever. For a limit that starts again, make a new offer.

### 4.1 Equipment in battle (server rules, **default** values, D58, as built D152)

| Item | Effect | Limits |
|---|---|---|
| **Level Up** | +3 battle levels at once, including their skill points: the battle exp rises to that of the new level, so it counts in the score | once per life; not above battle level 42; 3 per match |
| **Mine** | dropped at the tank's position, arms after 1.5 s, invisible to enemies, explodes when the body of an enemy tank touches it (1 u): every enemy whose body is within 4 u loses **30 % of its max health**. Kill credit to the owner, the exp only in the life that dropped it (like a bullet). Tanks with spawn protection neither trigger nor take a blast. Bases are safe zones (2 Teams): no mine is dropped inside one, and a tank whose centre is inside one neither triggers nor takes a blast | at most 2 lying per player; lives 90 s, and ends when its owner leaves the room (not when it dies); 1 s cooldown; 5 per match |
| **Camouflage Net** | the tank is invisible to enemies for 20 s; ends early when it fires (the fire button), takes or deals damage with its bullets, drones or body, or takes a gem (`GemLeave` names the tank); −15 % move speed while active | 60 s cooldown; 3 per match |
| **Detection Scope** | for 25 s, reveals camouflaged tanks and mines within 45 u of you (for you only) | 60 s cooldown; 3 per match |

- Cooldowns count from the use and hold over a new life of the same visit; effects end with the life. A blast of the own mine doesn't
  end a camouflage: the mine may lie far away.
- All numbers are game data (`gamedata/battle.json`, part `equipment`), so a change is a game-data release. The item ids of the
  protocol are fixed: 1 Level Up, 2 Mine, 3 Camouflage Net, 4 Detection Scope (`game-protocol.md` §3.5).
- Why percent: 60 fixed damage would kill a level 1 tank (60 HP) at once, but take only 9 % from a strong level 45
  tank (700 HP). With 30 %, one mine never kills a healthy tank, and it stays useful at every level.
- Equipment works in all modes. Teammates see each other's mines and camouflaged tanks; enemies don't.
- Server authority: "invisible" means the game-server **doesn't send** the hidden entity to that
  enemy (AOI filter, `realtime-and-rooms.md` §2). A hacked client can't reveal what it never
  received.
- Loadout: 4 equipment slots **(default)**. Each slot holds one equipment type. The battle profile carries `equipment`: item code →
  owned, for the filled slots; the lobby cuts each count at the per-match limit of the game data and puts it into the ticket
  (claim `items`). The game-server cuts again, and ignores codes it doesn't know.
- **Counted in the room, taken from the inventory afterwards** (Phase 3, step 3d, D143):

  | When | What happens |
  |---|---|
  | The ticket | carries the counts of the four slots from the battle profile: owned, at most the per-match limit |
  | In the room | the game-server counts the uses of the tank over all its lives in that room (a **visit**: from the ticket until the tank leaves the room) and refuses a use above the count. In endless modes "per match" means per visit. A takeover keeps the counts of the tank |
  | A life ends | its result lists the uses of that life (`itemsUsed`). Every use belongs to a life, and every life that ends writes its result, so nothing is missed. Ranking passes it on in `ResultRecorded` |
  | player-service | takes the uses out of `inventory` (`inventory_tx` reason `BATTLE_USE`), once per life id and item, never below 0. Also for a banned account and for a life older than 13 days, where the rewards are skipped (`ranking.md` §7) |

  Rooms run without the database, and there's one path back (the life result) instead of one per way a visit can end. The price: a
  new visit that starts before the results of the last one arrived (usually 1–2 s after the end of the life) gets the old counts in
  its ticket, so it can use the uses of the last visit once more (D153). The take never goes below 0; the row notes how many were
  missing (`missing`). Now and then that is normal; the nightly check `battle-uses` names a player with at least
  `battle.missing-alert` (10, twice the largest per-match count) missing items in a day, because that looks like a trick.
- **Release order** for the first version with equipment, and whenever these fields change: player-service and ranking-service
  first, then the game-servers, the lobby last. An older ranking-service or player-service ignores `itemsUsed`, so uses would never
  leave the inventory; the lobby turns equipment on by putting it into tickets (D153).

## 5. Inventory and loadout

- `inventory`: one row per item that the player has or had. The quantity 0 stays, for example after the last mine.
- `loadout`: avatar, cannon shape, skin and 4 equipment slots. An empty field means the **standard look** or an empty slot. So nobody
  needs to own the standard look; the three items `SHAPE_STANDARD`, `AVATAR_Default` and `SKIN_Default` exist only for the name and the picture.
- `PUT /me/loadout` always sends everything. Looks must be owned and have the right category. A slot can hold any equipment, also with
  the quantity 0: after buying mines again, the player doesn't have to choose the slot again. The same equipment can't be in two slots.
- If the look changes, `player.profile_version` rises, so the lobby reads the profile again. Slots don't count, nobody else sees them.
- The profile page (R7): feature upgrades (`progression.md` §4), class unlock choices,
  avatar/cannon shape choice, equipment slots, all in player-service.

## 6. Gem sinks and sources (balance check, default numbers)

| Source (blue / day, active player) | | Sink | |
|---|---|---|---|
| Gem pickups: 5 blue each, about 60 gems per hour | ≤ 300 | feature levels 1–10 (all 8 stats) | 8 × 5,500 = 44,000 blue |
| Daily quests: 30 each, 5 per day | ≤ 150 | cannon shapes / avatars / skins | 100–1,000 each, some only for red gems |
| Daily login: 650 per 7 days | 50–200 | equipment | 20–100 each |
| Gem gifts for new grades, 100–1,000 each | 10,450 in total | tank classes | 1,500–3,000 each |
| Overall quests, events, guild payouts | varies | exp boxes, packages | 150–1,300 and more |

A free player with 1 hour per day gets about **513 blue per day** plus the grade gifts (73 per day on average). The cannon features
need 53 % of that until level 100, so levels and gems arrive together, and almost half is free for classes, looks and equipment.
Only someone who plays about 3 hours per day runs out of gems. A paying player is faster, but the player level still opens the feature
levels. All results and assumptions: `progression-plan.md`. Tuned later from real data.

After about 200 days this free player owns everything that costs blue gems. So **every 4-week season needs 2 or 3 new looks**.

## 7. VIP (high gem spenders get bonuses, R7)

- `vip_points` += gems **spent** (not bought): 1 per blue gem, 10 per red gem **(default**, setting `vip.points-per-red`**)**.
  Converting doesn't count, which prevents double counting.
- `vip_rule(vip_level, min_points, daily_reward_pct, stat_bonus_pct, extra_daily_quests, badge)`
  **(default)**:

| VIP | Points | Daily rewards | Persistent stat bonus | Extra daily quests |
|---|---|---|---|---|
| 0 | 0 | — | — | — |
| 1 | 2,000 | +10 % | +1 % | 0 |
| 2 | 10,000 | +20 % | +2 % | 1 |
| 3 | 30,000 | +30 % | +3 % | 1 |
| 4 | 80,000 | +50 % | +4 % | 2 |
| 5 | 200,000 | +75 % | +5 % | 2 |

- The stat bonus counts against the persistent-bonus cap (`progression.md` §4.2).
- VIP is for life; points don't decay (D54).
- VIP level is shown as a badge (profile, leaderboard) and sent in the battle profile.
