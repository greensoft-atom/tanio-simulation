# HTTP API

Status: **DESIGN v3 (draft)**. JSON over HTTP(S) at `/api/v1`, routed by nginx to the owning
service (`services.md` §2). The exact item types depend on **[Q1, Q2]**.

## Conventions

- **Auth (D18)**: `Authorization: Bearer <access JWT>` on all endpoints except register, login,
  refresh and config.
  - Access JWT: RS256, signed by identity-service. Claims: `sub` (accountId), `sid` (login session
    id), `nick`, `roles`, `iat`, `exp` (30 min). Every service verifies it with the public key, so
    no call to identity is needed.
  - Refresh token: an opaque random value, stored hashed, rotated on every use, 30 days. Reusing a
    rotated token revokes the whole session (theft detection).
  - Logout or ban revokes the session. Access tokens are short-lived, and the lobby disconnects
    banned or revoked sessions immediately through the `AccountStatusChanged` event.
- **Errors**: HTTP status + `{ "error": { "code": "SHOP_INSUFFICIENT_FUNDS", "message": "...", "requestId": "..." } }`.
  The client switches on `code`.
- **Idempotency-Key** header (client UUID) is required on every request that changes state.
  Repeats return the first result.
- Integers for currency. ISO-8601 UTC times. Cursor pagination (`limit`, `cursor`).
- Unity 2019 can use either `JsonUtility` or Newtonsoft JSON. Payloads avoid top-level arrays.
- Rate limits: nginx `limit_req` per IP (stricter on `/auth/**`) and per account in services.
- An OpenAPI/Swagger UI per service on dev (springdoc) is the contract for the client team.

## identity-service: `/api/v1/auth`

| Method & path | Purpose |
|---|---|
| `POST /auth/register` | `{username, password, nickname?}`. Username: 4–20 characters `[a-z0-9_]`, unique. Password: 8–64 characters. Stored as BCrypt (cost 10) |
| `POST /auth/login` | `{username, password, clientVersion, deviceInfo}` → `{accessToken, refreshToken, expiresIn, accountId}`; records `login_history`; locks for 15 min after 10 failures within 15 min (per account and per IP) |
| `POST /auth/refresh` | `{refreshToken}` → new pair |
| `POST /auth/logout` | revoke the current session |
| `POST /auth/password` | change password (needs the old one); revokes the other sessions |
| `GET /auth/sessions` / `DELETE /auth/sessions/{sid}` | list and revoke login sessions |
| `GET /auth/login-history` | the player's own recent logins (time, IP, result) |
| `DELETE /auth/account` | account deletion (soft delete + anonymization job) |
| `GET /config` | min client version, maintenance flag, game-data version, enabled modes (no auth) |

## player-service: profile, progression, economy

| Area | Method & path | Purpose |
|---|---|---|
| Profile | `GET /me` | nickname#tag, avatar, level, exp, exp to the next level, wallet, equipped loadout, stats summary |
| | `PATCH /me` | nickname (validated, profanity filter, cooldown), avatar |
| | `GET /players/{id}` | public profile card |
| Progression | `GET /progression/levels` | level table: exp required + extra conditions per level |
| | `GET /me/cannons` | owned cannons with feature levels (damage, reload, bullet speed, penetration, …) and next-upgrade requirements |
| | `POST /me/cannons/{cannonId}/features/{feature}/upgrade` | checks conditions (player level ≥ X, cannon level, cost) → debit gems → feature level +1, in one transaction |
| Economy | `GET /me/wallet` · `GET /me/wallet/history` | balance and ledger |
| | `GET /shop/catalog` | items (cannon, avatar, cannon shape, hat, exp box, bundles), prices, requirements, offers; ETag |
| | `POST /shop/purchase` | `{offerId, expectedPrice}` → debit + grant in one transaction |
| | `GET /me/inventory` | owned items + quantities (exp boxes) |
| | `PUT /me/loadout` | equip `{cannonId, avatarId, cannonShapeId, hatId}` (ownership checked) |
| | `POST /me/boosts/{itemId}/arm` | arm an exp box for the next match (consumed by the lobby at match start) |

## ranking-service: results, stats, leaderboards

| Method & path | Purpose |
|---|---|
| `GET /leaderboards/{board}?mode=&period=daily\|weekly\|season\|alltime&limit=` | top N + my rank. Boards: `score`, `kills`, `level`, `wins` (match modes) |
| `GET /me/matches?cursor=` | recent life/match results |
| `GET /me/stats` · `GET /players/{id}/stats` | totals per mode (games, kills, deaths, best score, wins, play time) |

## lobby-service: REST part (live features are on `/ws/lobby`, see `lobby.md`)

| Method & path | Purpose |
|---|---|
| `GET /social/friends` | friends + current presence |
| `GET /social/friend-requests` | pending incoming/outgoing |
| `GET /social/catalog` | quick-chat phrases + emoticons (versioned) |
| `GET /social/players/search?nickname=` | find players to add |

## Internal endpoints (`/internal/**`, blocked by nginx, `X-Internal-Token`)

Listed in `services.md` §2: battle profile, boost consume, room reserve, status, results,
presence, and `/internal/events` for outbox delivery.

## Admin endpoints (`/admin/**`, admin role + nginx IP allow-list, audited)

identity: search accounts, ban/unban, revoke sessions · player: wallet adjust, grant item,
catalog/offer/requirement editing · ranking: reset or recompute boards, remove a cheater's
entries · lobby: kick, mode toggles, broadcast notice · game-server: drain, close room.
