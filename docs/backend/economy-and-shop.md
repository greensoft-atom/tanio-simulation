# Economy: Gems, Wallet, Payment, Shop, Equipment, VIP

Status: **DESIGN v1.3**. Implements D29–D32, D36, D38, D54–D56, D58, D77, D80–D82 and D97 (requirements R7, R12, R15, R16).
**In the code**: wallet, ledger, converting and VIP points (§1, §2, §7). The rest is the plan.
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
- Every transaction locks the player row first (`database.md` §5), then reads the balance, checks it and writes it. Too few gems →
  `SHOP_INSUFFICIENT_FUNDS`. No lost updates, and no negative balance except after a refund (§3).
- A repeated request (same `Idempotency-Key`) returns the first answer (`idempotent_request`). In addition, the unique key
  `(account_id, reason, ref_id, currency)` makes it impossible to book the same thing twice (`database-schema.md` §4.2).
- In-room gem pickups are credited in blue from the life result: **1 gem in the arena = 5 blue** (setting `pickup.blue-per-gem`,
  D82), at most 300 blue per game day (setting `pickup.daily-cap-blue`), so 60 gems. The result carries the number of gems;
  player-service calculates the blue amount.

## 3. Payment (our own payment API, R7)

For now we implement only our side: create an order, and when the payment API says it succeeded,
credit the wallet exactly once. The payment API is behind an interface, and the dev stub always
answers SUCCESS. The contract below is ours (D56). If the real API looks different, only the adapter class changes.

```
1. Client → POST /api/v1/payments/orders {productId}           (productId = a gem pack in payment_product)
   player-service: payment_order(id, account, product, amount, currency, status=CREATED)
   ← {orderId, amount, currency, paymentUrl}
2. Client opens paymentUrl in the browser; the player pays there (outside this backend)
3. Payment API → POST /api/v1/payments/callback                (server to server, signed)
   {orderId, paymentTxId, status: PAID|FAILED|REFUNDED, amount, currency, occurredAt}
   player-service: check signature, order, amount and currency → one transaction:
   order PAID (unique payment_tx_id) + credit gems + wallet_tx(PAYMENT)
4. Client → POST /api/v1/payments/orders/{orderId}/confirm     (when the player comes back to the game)
   still CREATED → PaymentGateway.verify(orderId) asks the payment API → same transaction as step 3
   ← {status, wallet}
```

- **Signature**: headers `X-Timestamp` and `X-Signature` = HMAC-SHA256 over `timestamp + "." + body`, with a shared secret
  from `/etc/tanio`. A callback with a wrong signature or a timestamp more than 5 min old is refused. nginx can also limit
  this path to the IPs of the payment API.
- **Lost callbacks**: a job asks `verify` for every order that has been `CREATED` for more than 2 min. Orders expire after
  30 min, with one last check at that moment.
  Callback, confirm and job use the same transaction, so a payment is credited once, whoever comes first. A payment that
  arrives after the expiry is still credited.
- **Amounts** come from `payment_product` on the server, never from the client. If the paid amount or currency is
  different, nothing is credited and the order gets the status `REVIEW` for an admin. Gems and price are copied into the order when
  it is created, so a later change of the pack doesn't matter.
- **Refund or chargeback** (`REFUNDED`) → order REVERSED + `wallet_tx(PAYMENT_REVERSAL)`. The balance may become negative.
  Then the player can't buy anything until the balance is 0 or more.
- `PaymentGateway` has two implementations: `StubPaymentGateway` (dev, always SUCCESS) and later `HttpPaymentGateway`.
  With the production profile the service **doesn't start** if the stub is configured.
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

Purchase (`POST /api/v1/shop/purchase {offerId, currency, expectedPrice}`), in one transaction:
1. Offer enabled and in its time window, for exp boxes the daily limit (`exp-box.daily-limit`, 0 = no limit, D77), `required_level` ≤ player level, per-account limit not
   reached, `expectedPrice` equals the current price. A mismatch returns `SHOP_PRICE_CHANGED`, so
   the client never pays a price it didn't show.
2. Debit the wallet (§2) in the chosen currency (it must be one the offer allows).
3. Grant: inventory row (or quantity +n), exp (EXP_BOX), contents (PACKAGE), unlock (TANK_CLASS).
4. Write `purchase` and `wallet_tx`. Add to the VIP points (§7). Something that is owned forever can't be bought twice
   (`SHOP_ALREADY_OWNED`).

### 4.1 Equipment in battle (server rules, **default** values, D58)

| Item | Effect | Limits |
|---|---|---|
| **Level Up** | +3 battle levels at once, including their skill points | once per life; not above battle level 42 |
| **Mine** | dropped at the tank's position, arms after 1.5 s, invisible to enemies, explodes when an enemy tank touches it: every enemy within 4 u loses **30 % of its max health**; kill credit to the owner | at most 2 active per player; lives 90 s; 5 per match |
| **Camouflage Net** | the tank is invisible to enemies for 20 s; ends early when it fires or takes damage; −15 % move speed while active | 60 s cooldown; 3 per match |
| **Detection Scope** | for 25 s, reveals camouflaged tanks and mines within 45 u of you (for you only) | 60 s cooldown; 3 per match |

- Why percent: 60 fixed damage would kill a level 1 tank (60 HP) at once, but take only 9 % from a strong level 45
  tank (700 HP). With 30 %, one mine never kills a healthy tank, and it stays useful at every level.
- Equipment works in all modes. Teammates see each other's mines and camouflaged tanks; enemies don't.
- Server authority: "invisible" means the game-server **doesn't send** the hidden entity to that
  enemy (AOI filter, `realtime-and-rooms.md` §2). A hacked client can't reveal what it never
  received.
- Loadout: 4 equipment slots **(default)**. Each slot holds one equipment type. The battle profile
  carries `{itemId, count}` for each slot, where count = min(owned, per-match limit).
- Consumption: the game-server counts uses and reports them in the life/match result. player-service
  debits the inventory from the `ResultRecorded` event (idempotent by lifeId, floored at 0). The lobby
  allows one active game session per account, so items can't be used twice in parallel.

## 5. Inventory and loadout

- `inventory(account_id, item_def_id, quantity, acquired_at)`.
- `loadout(account_id, cannon_shape_item_id, avatar_item_id, slot1..slot4_item_id,
  skin_item_id?)`. `PUT /me/loadout` checks ownership, and that each slot holds equipment.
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
