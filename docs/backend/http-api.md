# HTTP API

Status: **DESIGN v3.6 (draft), part of it exists**. JSON over HTTP(S) at `/api/v1`, routed by nginx to the owning
service (`services.md` §2). Every service is Spring Boot + Spring MVC (D25).

## Conventions

- **Auth (D18)**: `Authorization: Bearer <access JWT>` on all endpoints except register, login,
  refresh, config, news and the payment callback (which is signed).
  - Access JWT: RS256, signed by identity-service. Claims: `sub` (accountId), `sid` (login session
    id), `roles`, `iat`, `exp` (30 min). Every service verifies it with the public key, so
    no call to identity is needed.
  - Refresh token: `<session id>.<random>`, stored hashed, rotated on every use, 30 days. The token before the current one is
    still accepted for 60 s, because a phone can lose the answer. After that, using it again revokes the session (theft detection).
  - Logout or ban revokes the session. Access tokens are short-lived, and the lobby disconnects
    banned or revoked sessions immediately through the `AccountStatusChanged` event. player-service
    also stores the status, so a banned player can't change anything with a token that is still valid.
- **Errors**: HTTP status + `{ "error": { "code": "SHOP_INSUFFICIENT_FUNDS", "message": "...", "requestId": "..." } }`.
  The client switches on `code`.
- **`Idempotency-Key`** header (a new UUID from the client) is required on every request that spends or gives something: upgrade,
  convert, purchase, claim (D96). A repeat with the same key returns the first answer. Rules for the client: below.
- **`expectedPrice`**: the client sends the price that the player saw. If it changed in the meantime, the answer is
  409 `SHOP_PRICE_CHANGED` and nothing is paid. Then load the page again.
- Integers for currency. ISO-8601 UTC times. Cursor pagination (`limit`, `cursor`).
- Unity 2019 can use either `JsonUtility` or Newtonsoft JSON. Payloads avoid top-level arrays.
- Rate limits: nginx `limit_req` per IP (stricter on `/auth/**`) and per account in services.
- An OpenAPI/Swagger UI per service on dev (springdoc) is the contract for the client team.

## Implemented so far

| Part | State |
|---|---|
| `/auth` | register, login, refresh, logout, password. Not yet: the two session endpoints, login history, account deletion |
| `/me` | `GET /me`, without the guild summary (it comes with the guild) |
| cannon | `GET /me/features`, `POST /me/features/{feature}/upgrade` |
| wallet | `GET /me/wallet`, `GET /me/wallet/history`, `POST /me/wallet/convert` |
| admin | the endpoints marked in `administration.md` §4 |

Everything else in this file is the plan. The exact fields are on the Swagger page of each service:
`http://localhost:8110/swagger-ui.html` (identity), `:8120` (player).

| Error code | HTTP | Meaning |
|---|---|---|
| `VALIDATION_FAILED` | 400 | a field, a header or a value in the address is missing or wrong; the message names it |
| `BAD_REQUEST` | 400 | the body isn't valid JSON, or a field has the wrong type, for example an unknown currency |
| `AUTH_REQUIRED` | 401 | no access token, or it's wrong or expired |
| `AUTH_REFRESH_INVALID` | 401 | the refresh token is wrong, used or expired, or the session was ended. Show the login page |
| `AUTH_WRONG_LOGIN` | 401 | wrong username or password. The same answer for both, so nobody can find out which names exist |
| `FORBIDDEN` | 403 | logged in, but not allowed |
| `AUTH_BANNED` | 403 | the account is banned: at the login with the right password, and at every request that changes something |
| `AUTH_WRONG_PASSWORD` | 403 | password change: the old password is wrong. Counts like a wrong login |
| `AUTH_USERNAME_TAKEN` | 409 | |
| `AUTH_LOCKED` | 423 | 10 wrong passwords within 15 min; locked for 15 min |
| `AUTH_TOO_MANY_ATTEMPTS` | 429 | 50 wrong logins from one IP within 15 min |
| `FEATURE_NOT_FOUND` | 404 | the features are 0–7 |
| `FEATURE_MAX_LEVEL` | 409 | this feature has level 10 already |
| `FEATURE_GRADE_TOO_LOW` | 409 | the next level opens at a higher grade |
| `FEATURE_NO_POINT` | 409 | no free feature point |
| `SHOP_INSUFFICIENT_FUNDS` | 409 | not enough gems |
| `SHOP_PRICE_CHANGED` | 409 | the price or the exchange rate isn't what the player saw |
| `WALLET_CONVERT_OFF` | 409 | converting is switched off at the moment |
| `IDEMPOTENCY_KEY_REUSED` | 409 | mistake in the client: the same key with another request |
| `PLAYER_NOT_FOUND` | 404 | there's no player yet, or an admin asked for a wrong id. The client calls `GET /me` first after every login: that creates the player |
| `ACCOUNT_NOT_FOUND`, `EVENT_NOT_FOUND`, `SETTING_NOT_FOUND` | 404 | only admin endpoints |
| `ACCOUNT_WRONG_STATUS`, `ACCOUNT_IS_ADMIN` | 409 | only admin endpoints: for example the account is banned already |
| `SETTING_WRONG_TYPE` | 400 | only admin endpoints |
| `INTERNAL_ERROR` | 500 | our mistake; find it in the log with `requestId` |

**Rules for the client: requests that cost something**

1. Make a new UUID when the player presses the button, and send it as `Idempotency-Key`. Switch the button off until the answer
   is here.
2. No answer because of a bad connection? Send the **same request with the same key** again. The player pays once, and you get the
   first answer. This works for 2 days.
3. A refusal (4xx) isn't stored and costs nothing.
4. The answer already has the new gems and levels, so no second request is needed.

## identity-service: `/api/v1/auth`

| Method & path | Purpose |
|---|---|
| `POST /auth/register` | `{username, password}`. Username: 4–20 characters `[a-z0-9_]`, unique. Password: 8–64 characters and at most 72 bytes in UTF-8 (BCrypt ignores the rest; a Korean character has 3 bytes). Stored as BCrypt (cost 10). Answer 201 `{accountId}`; then log in. The nickname is chosen later with `PATCH /me` |
| `POST /auth/login` | `{username, password, clientVersion, deviceInfo}` → `{accessToken, refreshToken, expiresIn, accountId}`; records `login_history`; locks the account for 15 min after 10 failures within 15 min. An IP is blocked after 50 failures, because many phones can share one IP |
| `POST /auth/refresh` | `{refreshToken}` → new pair, the same answer as login. Rules for the client below |
| `POST /auth/logout` | revoke the current session → 204. Then the client forgets both tokens |
| `POST /auth/password` | `{oldPassword, newPassword}` → 204; revokes the other sessions |
| `GET /auth/sessions` / `DELETE /auth/sessions/{sid}` | list and revoke login sessions |
| `GET /auth/login-history` | the player's own recent logins (time, IP, result) |
| `DELETE /auth/account` | account deletion (soft delete + anonymization job) |
| `GET /config` | min client version, maintenance flag, game-data version (no auth). The enabled modes come from lobby in `hello` |

**Rules for the client: refresh token**

1. Store the new refresh token at once. Every token works only once.
2. Send only **one** refresh at a time. If several requests get 401 together, one of them refreshes and the others wait for it.
3. Refresh a few minutes before the access token ends (`expiresIn` seconds), or after a 401 `AUTH_REQUIRED`.
4. No answer because of a bad connection? Send the same refresh token again within 60 seconds.
5. `AUTH_REFRESH_INVALID`: show the login page. Any other error (no network, 500): try again later, don't log the player out.

## player-service: profile, progression, wallet, shop, payment, liveops

| Area | Method & path | Purpose |
|---|---|---|
| Profile | `GET /me` | nickname#tag, avatar, cannon shape, level, grade, exp / exp to next, free feature points, class choices left, cannon level and stars, wallet (blue, red), VIP level, guild summary, loadout |
| | `PATCH /me` | nickname (2–16 characters, profanity filter, first change free, then once per 30 days **(default)**), birthday `{month, day}` (once) |
| | `GET /players/{id}` | public profile card: nickname#tag, avatar, level, grade, cannon level and stars, VIP badge, guild tag |
| Progression | `GET /progression/rules` | player level table (exp, grade, points, class choices, gem gift), feature rules (required grade, prices, bonus), class tree with unlock rules, value and daily limit of an arena gem (ETag) |
| | `GET /me/features` | `{level, stars, grade, freeFeaturePoints, features: [{feature, level, bonusPct, next: {level, requiredGrade, priceBlue, priceRed, bonusPct}}]}`. `next` is empty at level 10 |
| | `POST /me/features/{feature}/upgrade` | `{currency: BLUE\|RED, expectedPrice}` → check grade, feature point, price, gems → debit + VIP points + level +1 in one transaction → `{cannon, wallet, vipLevel}` |
| | `GET /me/tank-classes` | unlocked classes, choices available, unlockable now |
| | `POST /me/tank-classes/{classId}/unlock` | spend a class choice (parent must be unlocked) |
| Wallet | `GET /me/wallet` · `GET /me/wallet/history?cursor=&limit=` | `{blue, red, bluePerRed}` · every gem movement with its reason, newest first |
| | `POST /me/wallet/convert` | `{redAmount, expectedBlue}` → red −n, blue +n × rate (D29) → `{blue, red}`. `expectedBlue` = `redAmount` × `bluePerRed`, as the player saw it |
| Payment | `GET /payments/products` | gem packs: id, gems, color, real price |
| | `POST /payments/orders` | `{productId}` → `{orderId, amount, currency, paymentUrl}` |
| | `POST /payments/orders/{orderId}/confirm` | after the payment page: asks the payment API if there was no callback yet (stub: success) → credits once → `{status, wallet}` |
| | `POST /payments/callback` | only for the payment API: signed, no JWT (`economy-and-shop.md` §3) |
| Shop | `GET /shop/catalog` | categories EXP_BOX, CANNON_SHAPE, AVATAR, EQUIPMENT, PACKAGE, TANK_CLASS (+SKIN); price_blue / price_red, required level, discount, time window; ETag |
| | `POST /shop/purchase` | `{offerId, currency, expectedPrice}` → checks (level gate, limit, price) → debit + grant in one transaction; EXP_BOX applied at once (D37) |
| Inventory | `GET /me/inventory` | owned items, equipment quantities |
| | `PUT /me/loadout` | `{avatarId, cannonShapeId, slots:[itemId×4], skinId?}` (ownership checked) |
| Quests | `GET /me/quests` | today's daily quests (with progress) and open overall quests |
| | `POST /me/quests/{questId}/claim` | claim a completed quest's reward |
| Rewards | `GET /me/rewards` | claimable reward boxes (daily login, birthday, holiday, compensation) and the 7-day calendar state |
| | `POST /me/rewards/{boxId}/claim` | claim one box |
| News | `GET /news?cursor=&limit=&lang=` | published news, pinned first, then newest first (no auth needed) |
| | `GET /news/{id}` | full text |

## ranking-service: results, stats, leaderboards

| Method & path | Purpose |
|---|---|
| `GET /leaderboards/{board}?mode=&period=daily\|weekly\|season\|alltime&limit=` | top N + my rank. Boards: `score`, `kills`, `level`, `wins` (match modes), `guild` (guild points), `guild_rating` (guild wars) |
| `GET /me/matches?cursor=` | recent life/match results |
| `GET /me/stats` · `GET /players/{id}/stats` (needs its own nginx rule, `database.md` §12) | totals per mode (games, kills, deaths, best score, wins, play time) |

## lobby-service: REST part (live features are on `/ws/lobby`, see `lobby.md`)

| Method & path | Purpose |
|---|---|
| `GET /social/friends` | friends + current presence |
| `GET /social/friend-requests` | pending incoming/outgoing |
| `GET /social/catalog` | quick-chat phrases + emoticons + guild battle commands (versioned) |
| `GET /social/players/search?nickname=` | find players to add |
| `GET /social/guilds?query=&cursor=` · `GET /social/guilds/{id}` | search guilds, guild card (level, stats, members, policy) |
| `POST /social/guilds` | create `{name, tag, joinPolicy}` (level and gem cost checked; gems debited through player-service) |
| `GET /social/guild` · `PATCH /social/guild` | my guild (members with presence, roles) · settings (leader) |
| `POST /social/guilds/{id}/join-requests` · `POST /social/guild/join-requests/{rid}/accept\|reject` | request to join · leader/vice decide |
| `POST /social/guild/invites {accountId}` · `POST /social/guild-invites/{iid}/accept\|decline` | invite · invitee decides |
| `POST /social/guild/leave` · `POST /social/guild/members/{id}/kick` | leave · kick |
| `POST /social/guild/members/{id}/role {role}` · `POST /social/guild/transfer {accountId}` · `DELETE /social/guild` | promote/demote · new leader · disband |
| `GET /social/guild/treasury?cursor=` | balance, income and payout history |
| `POST /social/guild/treasury/distribute` | leader: `{allocations:[{accountId, amount}], phraseId?}` (`guild.md` §3) |
| `GET /social/guild/matches?cursor=` · `GET /social/guild-matches/{id}` | my guild's match history · one match with sides, players, result |
| `GET /social/guild/challenges` · `POST /social/guild/challenges` | open challenges · leader/vice: `{guildId, format, rules, startsAt?}` |
| `POST /social/guild/challenges/{cid}/accept\|decline\|cancel` | leader/vice of the challenged guild · cancel: the challenger |
| `GET /social/contests?status=` · `GET /social/contests/{id}` | list · rules, prizes, standings or bracket, my guild's entry |
| `POST /social/contests/{id}/registration` · `PUT …` · `DELETE …` | tournament, leader/vice: register `{starters, substitutes}` · change · withdraw |
| `POST /social/contests/{id}/check-in` | confirm the guild is present |

## Internal endpoints (`/internal/**`, blocked by nginx, `X-Internal-Token`)

Listed in `services.md` §2: battle profile, room reserve, status, results, presence, news posting
by the system (`POST /internal/news`), and `/internal/events` for outbox delivery.

## Admin endpoints (`/api/v1/admin/<service>/**`)

All endpoints and their rules: `administration.md` §3 and §4. nginx allows only the IPs of the allow-list, every service checks
the role `ADMIN`, and every change is written to `admin_audit`. A game-server has no admin endpoints; it's stopped and drained
with the script `tanio`.
