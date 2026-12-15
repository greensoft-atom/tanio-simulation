# Economy: Gems, Wallet, Payment, Shop, Equipment, VIP

Status: **DESIGN v1**. Implements D29–D32, D36 and D38 (requirement R7). Service:
`player-service`, modules `economy` and `payment`, schema `tanio_player`. Numbers marked
**(default)** are proposals, kept in seed data. Open points: **Q13, Q14, Q15, Q17**.

## 1. Currencies

| | **Blue gem** | **Red gem** |
|---|---|---|
| Bought with real money | yes (cheaper packs) | yes (more expensive) |
| Earned in game | yes: gem pickups in rooms, quests, rewards, level rewards, guild payouts | no (only admin grants or special events) |
| Converted | ← from red | → into blue, one way, at a fixed rate (default **1 red = 10 blue**, Q13) |
| Spent on | items priced in blue, feature upgrades | items priced in red, feature upgrades, conversion |

- Every shop offer has a **price in blue, in red, or in both** (`price_blue`, `price_red`, each
  nullable, at least one set). When both are set, the client sends the chosen currency.
- The server never converts on its own during a purchase. If a player has only red gems for a
  blue-only item, they convert first: that's an explicit request with its own ledger rows.

## 2. Wallet and ledger

- `wallet(account_id, currency BLUE|RED, balance, version)`: one row per currency.
- Every change writes `wallet_tx(account_id, currency, delta, balance_after, reason, ref_type,
  ref_id, idempotency_key)`. Reasons: `PAYMENT`, `PURCHASE`, `CONVERT`, `FEATURE_UPGRADE`,
  `MATCH_PICKUP`, `QUEST`, `REWARD`, `LEVEL_REWARD`, `GUILD_PAYOUT`, `GUILD_CREATE`, `ADMIN`.
- A debit uses `UPDATE wallet SET balance = balance − ? WHERE account_id = ? AND currency = ? AND balance >= ?`.
  If no row is updated, the result is `SHOP_INSUFFICIENT_FUNDS`. No negative balances, no lost updates.
- Idempotency: unique `(account_id, idempotency_key)` on `wallet_tx`. A repeated request returns
  the first result.
- In-room gem pickups are credited in blue from the life result, with a per-day cap (default 300
  blue per day from pickups).

## 3. Payment (our own payment API, R7)

For now we implement only our side: create an order, and when the payment API says it succeeded,
credit the wallet exactly once. The payment API is behind an interface, and the dev stub always
answers SUCCESS.

```
1. Client → POST /api/v1/payments/orders {productId}           (productId = a gem pack in payment_product)
   player-service: payment_order(id, account, product, amount, currency(KRW/USD…), status=CREATED)
   ← {orderId, amount, currency}
2. Client → our payment API (outside this backend) with orderId  ← paymentTxId
3. Client → POST /api/v1/payments/orders/{orderId}/confirm {paymentTxId}
   player-service: PaymentGateway.verify(orderId, paymentTxId) → SUCCESS | FAILED | PENDING
   SUCCESS → one transaction: order PAID (unique payment_tx_id) + credit gems + wallet_tx(PAYMENT)
   ← {status, wallet}
(later) Payment API → POST /internal/payments/callback  (server-to-server, same idempotent path)
```

- `PaymentGateway` interface: `StubPaymentGateway` (dev, always SUCCESS, enabled by config) and
  later `HttpPaymentGateway` for the real API (Q15).
- Safety: amounts come from `payment_product` on the server, never from the client. One
  `payment_tx_id` can credit only once. Orders expire after 30 min. Refund or chargeback later →
  `wallet_tx(PAYMENT_REVERSAL)`, which may take the balance negative (then the account is flagged).
- Gem packs **(default)**: blue 1,200 / 3,000 / 8,000 (the client's `gempack_*` sizes) and red
  100 / 300 / 1,000.

## 4. Shop catalog

`item_def(id, category, code, name JSON, attributes JSON, required_level, enabled)` and
`shop_offer(id, item_def_id | bundle, quantity, price_blue, price_red, discount_pct, starts_at,
ends_at, limit_per_account, required_level, sort, enabled)`.

| Category | What it is | Price rule | Use |
|---|---|---|---|
| `EXP_BOX` | several sizes, e.g. Small 500 exp, Medium 2,000, Large 6,000 | per offer | **applied at once on purchase**: player exp += box exp → level-up check (R7) |
| `CANNON_SHAPE` | look of the tank's cannon/turret (Q14) | **blue only or red only** per item | owned forever; one is equipped; **can't be bought below `required_level`** (R7) |
| `AVATAR` | player picture shown in leaderboards, player lists, chat, profile card (Q14) | blue only or red only | owned forever; one is equipped; `required_level` |
| `EQUIPMENT` | battle consumables: Level Up, Mine, Camouflage Net, Detection Scope | blue, red or both | stackable quantity; put into loadout slots; used in battle |
| `PACKAGE` | "special goods": a discounted box of several items or gems | usually red | opened on purchase; contents go to inventory and wallet |
| `TANK_CLASS` | unlock a tank class (`progression.md` §4.3) | per offer | permanent unlock |
| `SKIN` | the client's 50 looks: 15 classic, 20 legendary, 15 hats (prices 100–400, list in `client-assets.md` §3) | blue | cosmetic, **one slot**: a hat is a complete look, not an extra part; kept only if Q14 says so |

Purchase (`POST /api/v1/shop/purchase {offerId, currency, expectedPrice}`), in one transaction:
1. Offer enabled and in its time window, `required_level` ≤ player level, per-account limit not
   reached, `expectedPrice` equals the current price. A mismatch returns `SHOP_PRICE_CHANGED`, so
   the client never pays a price it didn't show.
2. Debit the wallet (§2) in the chosen currency (it must be one the offer allows).
3. Grant: inventory row (or quantity +n), exp (EXP_BOX), contents (PACKAGE), unlock (TANK_CLASS).
4. Write `purchase` and `wallet_tx`. Add to the VIP points (§7).

### 4.1 Equipment in battle (server rules, **default** values, Q17)

| Item | Effect | Limits |
|---|---|---|
| **Level Up** | +3 battle levels at once, including their skill points | once per life; not above battle level 42 |
| **Mine** | dropped at the tank's position, arms after 1.5 s, invisible to enemies, explodes when an enemy tank touches it: 60 damage in a 4 u radius, kill credit to the owner | at most 2 active per player; lives 90 s; 5 per match |
| **Camouflage Net** | the tank is invisible to enemies for 20 s; ends early when it fires or takes damage; −15 % move speed while active | 60 s cooldown; 3 per match |
| **Detection Scope** | for 25 s, reveals camouflaged tanks and mines within 45 u of you (for you only) | 60 s cooldown; 3 per match |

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
| Gem pickups (cap) | ≤ 300 | feature levels 1–10 (all 8 stats) | 8 × 11,925 ≈ 95,000 blue |
| Daily quests | ~150 | cannon shapes / avatars | 200–2,000 each |
| Daily login | 50–200 | equipment | 20–100 each |
| Quests, level rewards, guild payouts | varies | exp boxes, packages | |

A free player maxes the features in about a year. A paying player gets there much faster, limited
by grade (player level), not only by money. Tuned later from real data.

## 7. VIP (high gem spenders get bonuses, R7)

- `vip_points` += gems **spent** (not bought): 1 per blue gem, 10 per red gem **(default)**.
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
- VIP is lifetime; points don't decay (Q13).
- VIP level is shown as a badge (profile, leaderboard) and sent in the battle profile.
