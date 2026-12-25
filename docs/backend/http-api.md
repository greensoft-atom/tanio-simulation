# HTTP API

Status: **v4.1** (2026-12-25, R43: checked against the code). Every endpoint in this file is built (Phases 1–6). v4.0 added the
endpoints of Phase 2 (R31): `POST /play`, boards and statistics. JSON over HTTP(S) at `/api/v1`, routed by nginx to the owning
service (`services.md` §2). Every service is Spring Boot + Spring MVC (D25).

## Conventions

- **Auth (D18)**: `Authorization: Bearer <access JWT>` on all endpoints except register, login,
  refresh, config, news and the payment callback (which is signed).
  - Access JWT: RS256, signed by identity-service. Claims: `sub` (accountId), `sid` (login session
    id), `roles`, `iat`, `exp` (30 min). Every service verifies it with the public key, so
    no call to identity is needed.
  - Refresh token: `<session id>.<random>`, stored hashed, rotated on every use, 30 days. The token before the current one is
    still accepted for 60 s, because a phone can lose the answer. After that, using it again revokes the session (theft detection).
  - Logout or ban revokes the session. Access tokens are short-lived: after a logout, a token that is still valid works up to its end
    (30 min), on REST and on the lobby socket (`lobby.md` §2). A ban acts at once: the lobby closes the socket through the
    `AccountStatusChanged` event, and player-service also stores the status, so a banned player can't change anything.
- **Errors**: HTTP status + `{ "error": { "code": "SHOP_INSUFFICIENT_FUNDS", "message": "...", "requestId": "..." } }`.
  The client switches on `code`.
- **`Idempotency-Key`** header (a new UUID from the client) is required on every request that spends or gives something: upgrade,
  convert, purchase, claim (D96). A repeat with the same key returns the first answer. Rules for the client: below.
- **`expectedPrice`**: the client sends the price that the player saw. If it changed in the meantime, the answer is
  409 `SHOP_PRICE_CHANGED` and nothing is paid. Then load the page again.
- Integers for currency. ISO-8601 UTC times. Cursor pagination (`limit`, `cursor`).
- The Unity client reads and writes this JSON with the generated code of the C# library (`csharp-client.md` §3), not with
  `JsonUtility` or Newtonsoft. Payloads avoid top-level arrays.
- Rate limits: nginx `limit_req` per IP (stricter on `/auth/**`). Per account in the services only where it matters: the lock after
  wrong passwords, 20 devices, 5 open orders, the chat (`lobby.md`).
- An OpenAPI/Swagger UI per service on dev (springdoc) is the contract for the client team.

## Implemented so far

| Part | State |
|---|---|
| `/auth` | register, login, refresh, logout, password, own devices, own logins, deleting the account. `GET /config` |
| `/me` | `GET /me` (without the guild: that is `GET /social/guild` and `hello` of the lobby socket), `PUT /me/nickname`, `PUT /me/birthday` |
| players | `GET /players/{id}`: the public card, with the guild |
| rules | `GET /progression/rules` |
| cannon | `GET /me/features`, `POST /me/features/{feature}/upgrade` |
| wallet | `GET /me/wallet`, `GET /me/wallet/history`, `POST /me/wallet/convert` |
| shop | `GET /shop/catalog`, `POST /shop/purchase` |
| inventory | `GET /me/inventory`, `PUT /me/loadout` |
| tank classes | `GET /me/tank-classes`, `POST /me/tank-classes/{classId}/unlock` |
| payment | `GET /payments/products`, `POST /payments/orders`, `POST /payments/orders/{orderId}/confirm`, `POST /payments/callback` |
| quests, rewards, news | `GET /me/quests`, `POST /me/quests/{questId}/claim`, `GET /me/rewards`, `POST /me/rewards/{boxId}/claim`, `GET /news`, `GET /news/{id}` (step 4a, 4b) |
| ranking | `GET /leaderboards/{board}`, `GET /me/matches`, `GET /me/match-results`, `GET /me/stats`, `GET /players/{id}/stats` (Phase 2, step 4e) |
| lobby | `POST /play`; friends, blocks, search, catalog, guilds, treasury, Guild War and contests under `/social/**` (Phases 3–5); the socket `/ws/lobby` (`lobby.md`) |
| admin | the endpoints marked in `administration.md` §4 |

The exact fields are on the Swagger page of each service on dev (`tanio.swagger=true`):
`http://localhost:8110/swagger-ui.html` (identity), `:8120` (player), `:8130` (ranking), `:8140` (lobby).

| Error code | HTTP | Meaning |
|---|---|---|
| `VALIDATION_FAILED` | 400 | a field, a header or a value in the address is missing or wrong; the message names it |
| `BAD_REQUEST` | 400 | the body isn't valid JSON, or a field has the wrong type, for example an unknown currency |
| `AUTH_REQUIRED` | 401 | no access token, or it's wrong or expired |
| `AUTH_REFRESH_INVALID` | 401 | the refresh token is wrong, used or expired, or the session was ended. Show the login page |
| `AUTH_WRONG_LOGIN` | 401 | wrong username or password. The same answer for both, so nobody can find out which names exist |
| `FORBIDDEN` | 403 | logged in, but not allowed |
| `AUTH_BANNED` | 403 | the account is banned: at the login with the right password, and at every request that changes something |
| `AUTH_WRONG_PASSWORD` | 403 | password change or deleting the account: the password is wrong. Counts like a wrong login |
| `AUTH_USERNAME_TAKEN` | 409 | |
| `AUTH_SESSION_NOT_FOUND` | 404 | ending a device: no session with this id in the own account |
| `CLIENT_TOO_OLD` | 426 | login or refresh: the game must be updated first. `GET /config` says the lowest version |
| `MAINTENANCE` | 503 | register, login, refresh during maintenance. Show the news; ask `GET /config` again later |
| `NICKNAME_INVALID` | 400 | 2–16 characters: A–Z, a–z, Korean syllables, digits and `_`, at least one letter. The message says what is wrong |
| `NICKNAME_NOT_ALLOWED` | 400 | the name contains a blocked word |
| `NICKNAME_TOO_SOON` | 409 | the last change was less than 30 days ago. `GET /me` says when it's possible again |
| `NICKNAME_FULL`, `BIRTHDAY_ALREADY_SET` | 409 | 10,000 players have this name already · the birthday can be set only once |
| `PAYMENT_BAD_SIGNATURE` | 401 | only the payment callback: wrong signature, or the timestamp is more than 5 min away |
| `AUTH_LOCKED` | 423 | 10 wrong passwords within 15 min; locked for 15 min |
| `AUTH_TOO_MANY_ATTEMPTS` | 429 | 50 wrong logins from one IP within 15 min; a try on a locked account counts too |
| `FEATURE_NOT_FOUND` | 404 | the features are 0–7 |
| `FEATURE_MAX_LEVEL` | 409 | this feature has level 10 already |
| `FEATURE_GRADE_TOO_LOW` | 409 | the next level opens at a higher grade |
| `FEATURE_NO_POINT` | 409 | no free feature point |
| `SHOP_INSUFFICIENT_FUNDS` | 409 | not enough gems |
| `SHOP_PRICE_CHANGED` | 409 | the price or the exchange rate isn't what the player saw |
| `SHOP_OFFER_NOT_FOUND` | 404 | the offer isn't on sale (any more). Load the catalog again |
| `SHOP_WRONG_CURRENCY` | 409 | the offer has no price in this kind of gems |
| `SHOP_LEVEL_TOO_LOW` | 409 | the item needs a higher player level (`requiredLevel`) |
| `SHOP_ALREADY_OWNED` | 409 | a look that the player has already, also as a part of a package |
| `SHOP_LIMIT_REACHED` | 409 | this offer was bought `limitPerAccount` times |
| `SHOP_DAILY_LIMIT` | 409 | no more exp boxes today. Possible again on the next game day |
| `PAYMENT_PRODUCT_NOT_FOUND`, `PAYMENT_ORDER_NOT_FOUND` | 404 | also for the order of another player |
| `PAYMENT_TOO_MANY_ORDERS` | 429 | 5 orders are open. They're closed after 30 min |
| `PAYMENT_OFF` | 503 | an admin switched new orders off, or no payment API is connected. `GET /payments/products` says `available: false` |
| `PAYMENT_UNAVAILABLE` | 503 | the payment API doesn't answer. Try again later |
| `PAYMENT_BAD_MESSAGE` | 400 | only the payment callback: a field is missing |
| `CLASS_NOT_FOUND` | 404 | there's no tank class with this id |
| `CLASS_ALREADY_UNLOCKED` | 409 | |
| `CLASS_PARENT_MISSING` | 409 | the class before it in the tree must be unlocked first |
| `CLASS_NO_CHOICE` | 409 | no free class choice |
| `ITEM_NOT_OWNED` | 409 | loadout: the player doesn't have this look |
| `LOADOUT_WRONG_ITEM` | 400 | for example a skin as avatar, or the same equipment in two slots |
| `WALLET_CONVERT_OFF` | 409 | converting is switched off at the moment |
| `IDEMPOTENCY_KEY_REUSED` | 409 | mistake in the client: the same key with another request |
| `PLAYER_NOT_FOUND` | 404 | there's no player yet, or an admin asked for a wrong id, or the account was deleted (public card). The client calls `GET /me` first after every login: that creates the player |
| `ACCOUNT_NOT_FOUND`, `EVENT_NOT_FOUND`, `SETTING_NOT_FOUND`, `ITEM_NOT_FOUND` | 404 | only admin endpoints |
| `ACCOUNT_WRONG_STATUS`, `ACCOUNT_IS_ADMIN` | 409 | admin endpoints: for example the account is banned already. `ACCOUNT_IS_ADMIN` also when an admin tries to delete the own account |
| `SETTING_WRONG_TYPE`, `SETTING_WRONG_VALUE`, `SHOP_OFFER_INVALID` | 400 | only admin endpoints. The message says what is wrong |
| `PAYMENT_WRONG_STATUS` | 409 | only admin endpoints: only an order in `REVIEW` can be accepted or refused |
| `ITEM_CANT_BE_TAKEN`, `CLASS_HAS_CHILDREN` | 409 | only admin endpoints: an exp box was opened already; another unlocked class needs this one |
| `CAMPAIGN_NOT_FOUND` · `MATCH_NOT_FOUND` | 404 | only admin endpoints: no such campaign · no such match in ranking |
| `CAMPAIGN_INVALID` · `BOX_INVALID` · `NEWS_INVALID` · `QUEST_INVALID` | 400 | only admin endpoints: a campaign, a gift box, a news item or a quest breaks a rule (`administration.md` §4.3). The message says which |
| `QUEST_OBJECTIVE_NOT_READY` · `QUEST_MODE_NOT_READY` | 400 | only admin endpoints: no result counts for this objective yet (`GUILD_WINS`, `PLAY_GUILD_MATCHES`) · no game data file for this mode |
| `QUEST_CODE_TAKEN` | 409 | only admin endpoints: another quest has this code |
| `BOARD_NOT_FOUND` | 404 | `GET /leaderboards/{board}`: the boards are `score`, `kills`, `wins` and `level` |
| `PLAY_GAME_DATA_MISMATCH` | 409 | `POST /play`: no game-server has the game data version of this client. An old client must be updated |
| `PLAY_MODE_CLOSED` | 409 | `POST /play`: an admin switched this mode off, or a guild mode: played only in guild matches (D174); a starter of an open guild match gets a ticket back into its room (D175) |
| `PLAY_GUILD_MATCH_OVER` | 409 | `POST /play` of a guild mode: the room of your guild match takes nobody any more (its end screen, or it is gone) |
| `PLAY_TOO_OFTEN` | 429 | `POST /play`: at most one call per 2 s |
| `PLAY_NO_ROOM` | 503 | `POST /play`: no game-server takes players at the moment, also while the free rooms are kept for a tournament (D188). Try again in a few seconds |
| `PLAY_UNAVAILABLE` | 503 | `POST /play`: a service that the lobby needs doesn't answer (also the node of your guild match). Try again in a few seconds |
| `PLAY_FRIEND_NOT_IN_GAME` | 409 | `POST /play` with `friendId` (Phase 3): the friend plays no game of this mode now, or isn't your friend (a block ends a friendship) |
| `PLAY_FRIEND_ROOM_FULL` | 503 | `POST /play` with `friendId` (Phase 3): the friend's room has no seat, or its game-server is down or stopping |
| `FRIEND_ALREADY` | 409 | a friend request: you are friends already (an accept is idempotent and answers 200) |
| `FRIEND_NOT_POSSIBLE` | 409 | a friend request: the other one has 200 friends, or a block is between you (one code, so a block can't be found out) |
| `FRIEND_LIMIT` | 409 | you have 200 friends, or 50 open requests |
| `FRIEND_REQUEST_NOT_FOUND` | 404 | the request was accepted, declined, cancelled or is older than 30 days, or its sender is banned or deleted |
| `BLOCK_LIMIT` | 409 | 500 players are blocked already |
| `CHAT_TOO_OFTEN` | 429 | lobby socket (Phase 3): more than 5 quick chats and emotes within 5 s |
| `PARTY_NOT_LEADER` | 409 | lobby socket: only the leader invites, kicks, promotes and plays (`lobby.md` §10) |
| `PARTY_FULL` | 409 | lobby socket: the party has 4 members |
| `PARTY_INVITE_GONE` | 409 | lobby socket: the invite ran out (60 s) or was declined, or its sender no longer leads a party |
| `PARTY_INVITE_NOT_POSSIBLE` | 409 | lobby socket: the player is offline, in a party, not a friend, or blocked (one code, so a block can't be found out) |
| `PARTY_NOT_READY` | 409 | lobby socket, `party.play`: `accountIds` of the members that can't play now (no socket, a game or ticket, other game data, banned, or a `/play` running) |
| `GUILD_SQUAD_EXISTS` · `GUILD_SQUAD_NONE` · `GUILD_SQUAD_FULL` | 409 | lobby socket, Guild War and Guild Clash (D175, D179, `lobby.md` §11): my guild has a squad already · has none (or I am in none) · it has its 5 or 10 |
| `GUILD_SQUAD_NOT_OPENER` · `GUILD_SQUAD_NOT_READY` · `GUILD_SQUAD_SIZE` | 409 | only who opened the squad queues, kicks, closes and accepts · the squad isn't full or not everybody is ready · the queues (ranked war, Guild Clash) take squads of 5, or the challenge has another size |
| `GUILD_SQUAD_BUSY` · `GUILD_SQUAD_PLAYING` | 409 | the squad is in the queue or starting a match (nobody leaves for that second) · it plays a guild match now |
| `GUILD_CHALLENGER_NOT_READY` | 409 | `squad.accept`: the guild that challenged has no full and ready squad of that size now |
| `GUILD_WAR_TOO_NEW` · `GUILD_WAR_QUEUE_CLOSED` | 409 | a member plays guild wars after `guild.treasury-member-hours` (24 h) in the guild · the guild queues (ranked war and Guild Clash) are closed at this hour (`guild-war.open-hours`) |
| `GUILD_WAR_NOT_READY` | 409 | in `squad.failed` (D175): `accountIds` of the squad's own starters that can't play now (no socket, a game or ticket, other game data than most starters, banned, a new member; empty: players of another guild); nobody plays |
| `GUILD_CHALLENGE_SELF` · `GUILD_CHALLENGE_OPEN` · `GUILD_CHALLENGE_LIMIT` | 409 | `POST /social/guild/challenges`: your own guild · your guild has an open or agreed challenge to this guild · your guild has 5 open or agreed ones, or sent 10 in the last hour |
| `GUILD_CHALLENGE_GONE` | 409 | the challenge isn't open any more (ran out, declined, cancelled, accepted; an agreed one can't be cancelled from its time on), or it isn't to or from your guild |
| `GUILD_CHALLENGE_NOW` · `GUILD_CHALLENGE_NOT_YET` | 409 | `…/agree`: a challenge for now isn't agreed, it is started with a ready squad · `squad.accept`: a challenge at a time that isn't agreed yet, or more than 5 min before its time (D183) |
| `GUILD_MATCH_NOT_FOUND` · `GUILD_MATCH_ENDED` | 404 · 409 | admin endpoints: no such guild match · it ended already. `GUILD_MATCH_ENDED` also in `squad.failed`: an admin ended the match while its room opened |
| `CONTEST_NOT_FOUND` · `CONTEST_ENDED` | 404 · 409 | admin endpoints of contests (D184): no such contest · it is closing, finished or cancelled, so it can't change |
| `CONTEST_NOT_DRAFT` · `CONTEST_OFF` | 409 · 409 | admin endpoints of contests (D185): only a draft changes its rules, level and window, and only a draft is published · `contest.enabled` is 0, so nothing is published |
| `CONTEST_REGISTRATION_CLOSED` · `CONTEST_CHECK_IN_CLOSED` | 409 | a tournament (D186): its registration isn't open now (a withdrawal: the bracket is made) · the check-in is only from 20 to 5 min before the start |
| `CONTEST_NOT_ENTERED` · `CONTEST_GUILD_LEVEL` | 404 · 409 | your guild isn't registered for this tournament · its level is below the tournament's `minGuildLevel` |
| `CONTEST_ROSTER_TAKEN` · `CONTEST_FULL` | 409 | a player of the roster is on another guild's roster in this tournament · as many guilds wait as there are places |
| `CONTEST_NOT_RUNNING` · `CONTEST_SLOT_NOT_FOUND` | 409 · 404 | admin endpoints of a tournament's slot (D186): it isn't a tournament that runs · the bracket has no such round and slot |
| `CONTEST_SLOT_DECIDED` · `CONTEST_SLOT_WAITING` | 409 | `…/decide`: the slot is decided (play it again first) · one of its guilds isn't known yet (decide the slot before it) |
| `CONTEST_SLOT_BYE` · `CONTEST_SLOT_NOT_BEGUN` · `CONTEST_SLOT_NEXT_BEGUN` | 409 | `…/replay`: the slot has no two guilds to play · its first game is still ahead · the slot after it is due, plays, is decided or is a final between its games |
| `CONTEST_GAME_DECIDED` | 409 | in `squad.failed` (D186): the tournament game isn't due any more (decided, or the tournament ended), its squads don't start |
| `GUILD_SQUAD_ROSTER` | 409 | `squad.join` of a tournament squad (D186): only the players on the guild's roster for the tournament join |
| `GUILD_IN_TOURNAMENT` | 409 | your guild or the other one checked in to a tournament that goes on: no queue, challenge, agree or accept until it is out (D186); also a check-in while in another one |
| `GUILD_NAME_INVALID` · `GUILD_NAME_NOT_ALLOWED` | 400 | guild name or tag: not the format of `guild.md` §7.1 · a blocked word |
| `GUILD_NAME_TAKEN` · `GUILD_TAG_TAKEN` | 409 | another guild has this name or tag (without case) |
| `GUILD_LEVEL_TOO_LOW` | 409 | creating below `guild.create-level`, or joining below the guild's lowest level |
| `GUILD_NONE` · `GUILD_NOT_FOUND` · `GUILD_MEMBER_NOT_FOUND` | 404 | you aren't in a guild · no such active guild · this player isn't in your guild |
| `GUILD_REQUEST_NOT_FOUND` · `GUILD_INVITE_NOT_FOUND` | 404 | the request or invite isn't open (any more) |
| `GUILD_NOT_ALLOWED` | 403 | your role can't do this (also `guild.broadcast` on the socket) |
| `GUILD_ALREADY_MEMBER` · `GUILD_PLAYER_IN_GUILD` | 409 | you are in a guild · the other player is in a guild |
| `GUILD_COOLDOWN` | 409 | you (or the player) left a guild less than 24 h ago |
| `GUILD_CREATING` | 409 | the guild waits for player-service to take the fee; try again in a minute |
| `GUILD_CLOSED` · `GUILD_FULL` | 409 | only by invite · the member cap of the level is reached |
| `GUILD_REQUEST_LIMIT` · `GUILD_INVITE_LIMIT` · `GUILD_VICE_LIMIT` | 409 | 5 open requests of a player · 50 open invites of a guild · 2 vices |
| `GUILD_LEADER_MUST_TRANSFER` · `GUILD_NOT_EMPTY` | 409 | a leader leaves or disbands while other members are there |
| `GUILD_LEADER_ACTIVE` | 409 | a claim: the leader was here less than 14 days ago, or plays now |
| `GUILD_TREASURY_TOO_LOW` · `GUILD_TREASURY_NOT_EMPTY` | 409 | a payout or an admin correction is more than the treasury has · the last member disbands or leaves while the treasury has gems (step 4f) |
| `GUILD_PAYOUT_TOO_EARLY` · `GUILD_PAYOUT_DAILY_CAP` | 409 | the receiver joined less than `guild.treasury-member-hours` ago · the receiver would get more than `guild.payout-daily-cap` today; the message names it and what it can still get |
| `INTERNAL_ERROR` | 500 | our mistake; find it in the log with `requestId` |

**Rules for the client: requests that cost something**

1. Make a new UUID when the player presses the button, and send it as `Idempotency-Key`. Switch the button off until the answer
   is here.
2. No answer because of a bad connection? Send the **same request with the same key** again. The player pays once, and you get the
   first answer. This works for 2 days.
3. A refusal (4xx) isn't stored and costs nothing.
4. The answer already has the new gems and levels, so no second request is needed.

**Rules for the client: shop**

1. Load `GET /shop/catalog` after the login and when the shop page opens. Keep the answer and its header `ETag`, and send it next time
   as `If-None-Match`. If nothing changed, the answer is 304 without a body.
2. `items` has every item with name and level, also those that aren't sold any more, because a player may still own one. `offers` has
   only what is on sale now. The names in the inventory and the loadout are found with `itemId`.
3. Hide or grey out what can't be bought: `requiredLevel` is too high; the look is in the inventory; the class is in `unlocked`; the
   number in `limitedOffersBought` equals `limitPerAccount`. The server checks everything again.
4. `received` in the answer of a purchase is for the window "You received …". `level` has the new player level, also after an exp box.

**Rules for the client: buying gems**

1. `GET /payments/products`. If `available` is false, show "not possible at the moment" instead of the packs. The price is
   `amountMinor` in the smallest unit: 199 USD = 1.99 USD.
2. `POST /payments/orders` with the `productId`. Open `paymentUrl` in the browser. Nothing is paid before that, so no `Idempotency-Key`
   is needed: a second order that isn't paid simply ends after 30 min.
3. When the player comes back to the game, `POST /payments/orders/{orderId}/confirm`. The answer has the order and the new gems.
   `CREATED` = not paid yet: ask again a few seconds later, at most for a minute, then say "we'll add the gems as soon as the payment
   arrives". The server books it alone, also if the game is closed.
4. Confirm can be called as often as needed; the gems are never given twice.

## identity-service: `/api/v1/auth`

| Method & path | Purpose |
|---|---|
| `POST /auth/register` | `{username, password}`. Username: 4–20 characters `[a-z0-9_]`, unique. Password: 8–64 characters and at most 72 bytes in UTF-8 (BCrypt ignores the rest; a Korean character has 3 bytes). Stored as BCrypt (cost 10). Answer 201 `{accountId}`; then log in. The nickname is chosen later with `PUT /me/nickname` |
| `POST /auth/login` | `{username, password, clientVersion, deviceInfo}` → `{accessToken, refreshToken, expiresIn, accountId}`; records `login_history`; locks the account for 15 min after 10 failures within 15 min. An IP is blocked after 50 failures, because many phones can share one IP. The username is read in lower case; another name than `[a-z0-9_]{4,20}` is a wrong login. A locked account answers `AUTH_LOCKED` without checking the password. At most 20 devices: a new login ends the oldest one |
| `POST /auth/refresh` | `{refreshToken, clientVersion?}` → new pair, the same answer as login. Send `clientVersion` after an update of the game. Rules for the client below |
| `POST /auth/logout` | revoke the current session → 204. Then the client forgets both tokens |
| `POST /auth/password` | `{oldPassword, newPassword}` → 204; revokes the other sessions. Not while banned (`AUTH_BANNED`) |
| `GET /auth/sessions` | `{currentSessionId, sessions: [{id, device, clientVersion, ip, createdAt, lastUsedAt}]}`: the devices where the player is logged in |
| `DELETE /auth/sessions/{sid}` | log out one device, for example a lost phone → 204 |
| `GET /auth/login-history?cursor=&limit=` | the own logins of 90 days, newest first: `{items: [{at, result, ip, clientVersion}], nextCursor}`. Also the wrong passwords |
| `POST /auth/account/delete` | `{password}` → 204. At once and final (D107): the username is free again, the nickname becomes `~<id>`, gems and items are lost |
| `GET /config` | no login: `{minClientVersion, maintenance, gameDataVersion, serverTime}` (D106; from Phase 2 `gameDataVersion` is the version of the game data files, D112). The enabled modes come from lobby in `hello` |

**Rules for the client: start of the game**

1. `GET /config` first. `maintenance: true`: show the news and ask again every minute. `minClientVersion` newer than the game: show
   "please update" with a link to the store.
2. Then log in or refresh. `CLIENT_TOO_OLD` and `MAINTENANCE` can come here too, if a switch changed in the meantime.
3. A new `gameDataVersion`: load `GET /progression/rules` and `GET /shop/catalog` again (both with their ETag).

**Rules for the client: refresh token**

1. Store the new refresh token at once. Every token works only once.
2. Send only **one** refresh at a time. If several requests get 401 together, one of them refreshes and the others wait for it.
3. Refresh a few minutes before the access token ends (`expiresIn` seconds), or after a 401 `AUTH_REQUIRED`.
4. No answer because of a bad connection? Send the same refresh token again within 60 seconds.
5. `AUTH_REFRESH_INVALID`: show the login page. Any other error (no network, 500): try again later, don't log the player out.

## player-service: profile, progression, wallet, shop, payment, liveops

| Area | Method & path | Purpose |
|---|---|---|
| Profile | `GET /me` | nickname#tag, `nextNicknameChange` (empty = now), `birthday` (empty until set), level, grade, exp / exp to next, free feature points, class choices left, cannon level and stars, wallet (blue, red), VIP level, loadout. No guild: that is in `GET /social/guild` and in `hello` of the lobby socket |
| | `PUT /me/nickname` | `{nickname}` → `{nickname, tag, nextNicknameChange}`. Rules: D108. The first change at once, then every 30 days. The tag stays if it's free for the new name. The same name again changes nothing |
| | `PUT /me/birthday` | `{month, day}` → `{month, day}`. Once; the same date again changes nothing. 29 February is possible |
| | `GET /players/{id}` | public card: `{accountId, nickname, tag, level, grade, cannon: {level, stars}, vipLevel, look: {avatarId, cannonShapeId, skinId}, guild}`; `guild` = `{id, name, tag, level}` or null (step 4f, `guild.md` §9). Deleted accounts: 404 |
| Progression | `GET /progression/rules` | `{levels: [{level, grade, expToNext, featurePoints, classChoices, giftBlue, giftRed}], features: [{feature, level, requiredGrade, priceBlue, priceRed, bonusPct}], tankClasses: [{id, name, tier, parent, free}], arenaGem: {bluePerGem, dailyCapBlue}}`, with ETag |
| | `GET /me/features` | `{level, stars, grade, freeFeaturePoints, features: [{feature, level, bonusPct, next: {level, requiredGrade, priceBlue, priceRed, bonusPct}}]}`. `next` is empty at level 10 |
| | `POST /me/features/{feature}/upgrade` | `{currency: BLUE\|RED, expectedPrice}` → check grade, feature point, price, gems → debit + VIP points + level +1 in one transaction → `{cannon, wallet, vipLevel}` |
| | `GET /me/tank-classes` | `{freeChoices, unlocked: [ids], available: [ids]}`. `available` = the parent is unlocked, so it can be chosen or bought now |
| | `POST /me/tank-classes/{classId}/unlock` | spend a class choice (parent must be unlocked) → the same answer as `GET`. Needs an `Idempotency-Key`. With gems: buy its offer in the shop |
| Wallet | `GET /me/wallet` · `GET /me/wallet/history?cursor=&limit=` | `{blue, red, bluePerRed}` · every gem movement with its reason, newest first |
| | `POST /me/wallet/convert` | `{redAmount, expectedBlue}` → red −n, blue +n × rate (D29) → `{blue, red}`. `expectedBlue` = `redAmount` × `bluePerRed`, as the player saw it |
| Payment | `GET /payments/products` | `{available, products: [{id, code, gems, currency, amountMinor, realCurrency}]}` |
| | `POST /payments/orders` | `{productId}` → `{order, paymentUrl}`. `order`: `{id, gems, currency, amountMinor, realCurrency, status, createdAt, expiresAt, …}` |
| | `POST /payments/orders/{orderId}/confirm` | after the payment page: asks the payment API if it isn't paid yet (test payment: paid) → books once → `{order, wallet}` |
| | `POST /payments/callback` | only for the payment API: signed, no JWT → `{outcome}` (`economy-and-shop.md` §3) |
| Shop | `GET /shop/catalog` | `{items: [{id, category, code, name: {en, ko}, attributes, requiredLevel, enabled}], offers: [{id, itemId, quantity, priceBlue, priceRed, discountPct, startsAt, endsAt, limitPerAccount, sort, enabled}]}`, with `ETag`. An empty price = not sold for these gems |
| | `POST /shop/purchase` | `{offerId, currency, expectedPrice}` → checks → pay and get in one transaction → `{purchaseId, received: {items: [{itemId, quantity, owned}], tankClasses, exp, blue, red}, wallet, vipLevel, level: {level, grade, exp, expToNext, freeFeaturePoints, freeClassChoices}}`. Exp boxes and packages are opened at once (D37) |
| Inventory | `GET /me/inventory` | `{items: [{itemId, quantity}], limitedOffersBought: {offerId: times}, expBoxesLeftToday}`. The last one is empty if there's no daily limit |
| | `PUT /me/loadout` | `{avatarId, cannonShapeId, skinId, slots: [itemId × 4]}`, always complete: an empty look = the standard one, `null` in `slots` = an empty slot. Looks must be owned; equipment may be in a slot although it's used up |
| Quests ✔ | `GET /me/quests?lang=en\|ko` | the first call of a game day draws the daily set (D160). `{day, resetsAt, daily: [quest], overall: [quest]}`, quest = `{questId, code, kind, title, objective, mode, target, progress, completedAt, claimedAt, reward}`: today's daily quests, also claimed ones, and the open overall quests that aren't claimed. `target` and `progress` are in minutes for `PLAY_MINUTES`; `reward` is what a claim gives now (daily quests with the VIP bonus). Progress comes only from the server's results |
| | `POST /me/quests/{questId}/claim` | needs an `Idempotency-Key` → `{questId, received, wallet, level}` (the shapes of `/shop/purchase`). 409 `QUEST_NOT_DONE`, `QUEST_CLAIMED`; 404 `QUEST_NOT_FOUND`: not one of today's quests, or not an open overall quest. A daily quest that isn't claimed is gone at `resetsAt` |
| Rewards ✔ | `GET /me/rewards` | first makes the boxes that are due (today's daily gift, the birthday, running campaigns), then `{boxes: [{id, source, sourceRef, reward: {blue, red, exp, items: [{code, qty}]}, name: {en, ko} or null, availableFrom, expiresAt, claimedAt, createdAt}], calendar: {nextDay, claimedToday, days: [reward × 7], loginDays}}`, the newest box first. Call it after each login and when a game day starts (D159) |
| | `POST /me/rewards/{boxId}/claim` | needs an `Idempotency-Key` → `{boxId, received, wallet, level}` (the shapes of `/shop/purchase`). 409 `REWARD_CLAIMED`, `REWARD_EXPIRED`; 404 `REWARD_NOT_FOUND` |
| News ✔ | `GET /news?lang=en\|ko` | no token. `{items: [{id, category, title, body: null, imageUrl, pinned, publishAt}]}`: what is visible now, at most 50, pinned first, then the newest, with `ETag` (304 with `If-None-Match`). English where a Korean text is missing |
| | `GET /news/{id}?lang=` | one item with its `body`; 404 `NEWS_NOT_FOUND` if it isn't visible |

## ranking-service: results, stats, leaderboards

Built in Phase 2 (`ranking.md`). Unknown board: 404 `BOARD_NOT_FOUND`. Unknown mode or period: 400 `VALIDATION_FAILED`.

| Method & path | Purpose |
|---|---|
| `GET /leaderboards/{board}?mode=&period=day\|week\|season\|all&limit=` | top N (50, at most 100) + my entry and rank (`ranking.md` §5.4). Boards: `score`, `kills`, `wins` (per mode; `wins` in match modes, step 4e), `level`. The guild boards are in the lobby (`GET /social/guild-boards`, below). Each entry has `guildTag` (step 4f; empty = none) |
| `GET /me/matches?cursor=&limit=` | own lives of the last 35 days, newest first (without the empty final lives of matches) |
| `GET /me/match-results?cursor=&limit=` | own matches of the last 35 days, newest first: outcome `WON`/`LOST`/`DRAW`, `qualified`, team, score, kills, seconds (`ranking.md` §11, step 4e) |
| `GET /me/stats` · `GET /players/{id}/stats` (nginx sends both to ranking-service) | totals per mode and in all: games, wins, kills, deaths, best score, play time |

## lobby-service: REST part (live features are on `/ws/lobby`, see `lobby.md`)

| Method & path | Purpose |
|---|---|
| `POST /play` | `{mode, gameDataVersion, friendId?}` → `{mode, wsPath, ticket, expiresAt}`: a seat in a room and the ticket for the game-server (Phase 2, `lobby.md` §4.1); with `friendId` a seat in the friend's room (step 3b, `lobby.md` §10). Then `game-protocol.md` §2 |

Phase 3 (D137–D141, D144; ✔ = built, D146–D149, D154). The live part is the socket `/ws/lobby` (`lobby.md` §2–§3), presence included;
everything stored is here:

| Method & path | Purpose | Step |
|---|---|---|
| `POST /play` with `friendId` | a seat in the room of a friend (`lobby.md` §10) | 3b ✔ |
| `GET /social/friends` | friends with their cards, by name (presence comes over the socket) | 3a ✔ |
| `GET /social/friend-requests` | open requests, in and out | 3a ✔ |
| `POST /social/friend-requests` | `{nickname, tag}` or `{accountId}` (`lobby.md` §8) | 3a ✔ |
| `POST /social/friend-requests/{id}/accept\|decline` · `DELETE /social/friend-requests/{id}` | the receiver decides · the sender cancels | 3a ✔ |
| `DELETE /social/friends/{accountId}` | remove a friend | 3a ✔ |
| `GET /social/blocks` · `PUT /social/blocks/{accountId}` · `DELETE /social/blocks/{accountId}` | blocked players · block · unblock | 3a ✔ |
| `GET /social/players/search?q=` | `Name#0042` or a nickname prefix (3+ characters), at most 20 | 3a ✔ |
| `GET /social/catalog` | quick-chat phrases, emotes and guild battle commands (`commands`, step 4f), with a version and an ETag (`lobby.md` §9) | 3b ✔ |
| `GET /social/guilds?query=` · `GET /social/guilds/{id}` | search active guilds by a name or tag prefix (2+ characters; none: the biggest), at most 20 · guild card | 3e ✔ |
| `POST /social/guilds` | create `{name, tag, joinPolicy?}` (`REQUEST` if empty); level and gems checked; the gems through player-service (`guild.md` §7.1) | 3e ✔ |
| `GET /social/guild` · `PATCH /social/guild` | my guild: card, exp, my role, `war {rating, tier, rankedWars}` (step 5b), members with role, join time and presence, open requests and invites · settings `{joinPolicy?, minLevelToJoin?}` (leader) | 3e ✔ |
| `POST /social/guilds/{id}/join-requests` · `DELETE /social/guild-join-requests/{rid}` | join or request to join (`{joined, requestId, guild}`) · cancel my request | 3e ✔ |
| `POST /social/guild/join-requests/{rid}/accept\|reject` | leader or vice decides | 3e ✔ |
| `POST /social/guild/invites {accountId}` · `DELETE /social/guild/invites/{iid}` | invite · cancel an invite (leader or vice) | 3e ✔ |
| `GET /social/guild-invites` · `POST /social/guild-invites/{iid}/accept\|decline` | my open invites and requests · the invited player decides | 3e ✔ |
| `POST /social/guild/leave` · `POST /social/guild/members/{id}/kick` | leave (a lone leader disbands) · kick | 3e ✔ |
| `POST /social/guild/members/{id}/role {role}` · `POST /social/guild/transfer {accountId}` | `VICE` or `MEMBER` · a new leader | 3e ✔ |
| `POST /social/guild/claim` · `DELETE /social/guild` | claim the lead after 14 days without the leader · disband (no other members) | 3e ✔ |

The treasury (step 4f, `guild.md` §3, §8, D172):

| Method & path | Purpose | Step |
|---|---|---|
| `GET /social/guild/treasury?limit=&cursor=` | every member: balance, today's income, the daily cap, the ledger newest first (a payout with receiver and phrase) | 4f ✔ |
| `POST /social/guild/treasury/distribute` | leader, with an `Idempotency-Key`: `{allocations:[{accountId, amount}] (1–50), phraseId?}` → `{blue, payouts [{payoutId, accountId, amount}]}` | 4f ✔ |

Guild War (step 4g, `guild-battles.md` §3–§7, D175). Squads, the ranked queue and the acceptance of a challenge are socket messages
(`squad.*`, `lobby.md` §11), as they live only in memory:

| Method & path | Purpose | Step |
|---|---|---|
| `GET /social/guild/matches?limit=&cursor=` | any member: my guild's guild matches, newest first: kind, rule set, stat policy, rated, paid, status, end reason, the sides with their guild, kills, place, rating before and after and treasury income | 4g ✔, 5c ✔ |
| `GET /social/guild/challenges` | any member: the pending challenges that my guild sent or got (`OPEN`, or `AGREED` at a time), oldest first: `{challengeId, from, to, playersPerSide, ruleSet, statPolicy, startsAt, status, createdBy, guildMatchId, createdAt, expiresAt}` | 4g ✔, 5c ✔ |
| `POST /social/guild/challenges {guildId, playersPerSide, ruleSet?, statPolicy?, startsAt?}` | leader or vice: challenge another guild to a friendly match, 5 v 5 or 10 v 10, `KILLS` (default) or `DOMINATION`, `NORMAL` (default) or `EQUAL` stats. For now: open 10 min, its opener accepts with `squad.accept`. At a time (`startsAt` a full minute, 15 min to 7 days ahead; the minute of now + 15 min counts): answered within 24 h and before its time. Its leader and vices get `notify GUILD_CHALLENGE` | 4g ✔, 5c ✔ |
| `POST /social/guild/challenges/{id}/agree` | leader or vice of the challenged guild: yes to a challenge at a time (`AGREED`, who challenged gets `notify GUILD_CHALLENGE_AGREED`); from 5 min before its time to 10 min after it the opener starts it with `squad.accept` (D183) | 5c ✔ |
| `POST /social/guild/challenges/{id}/decline` · `…/cancel` | leader or vice of the challenged guild: no to an open challenge (who challenged gets `notify GUILD_CHALLENGE_DECLINED`) · of the guild that challenged: take back an open one; of either guild: call off an agreed one before its time. Both ways the other's leaders and vices get `notify GUILD_CHALLENGE_CANCELLED`, after the reminder every member of both guilds | 4g ✔, 5c ✔ |
| `GET /social/guild-boards?board=rating\|week\|season-points` | the top 100 guilds by rating (rated wars, the rating of this season) or by guild points of this game week or season, read again after 30 s: `{board, periodKey, entries [{rank, guild, value, rankedWars, tier}], readAt}`; `periodKey` null for the rating and before the first season | 4g ✔, 5b ✔ |
| `GET /social/contests` | guild contests (step 5d, D184) for every player: `running` (also while the prizes are paid), `coming` and the last 10 `ended` (finished or cancelled); each `{contestId, type, seasonKey, name, status, statPolicy, minGuildLevel, maxGuilds, registrationOpensAt, registrationClosesAt, startsAt, endsAt}`. Drafts are not shown | 5d ✔ |
| `GET /social/contests/{id}` | one contest: `contest`, `rules`, `prizes`, `standings` (the first 100: of a running season the order now, read again after 30 s, with the prize each place would get; from the close the places with the prize and `paidAt`) and `myGuild {guildId, place, points, rankedWars, tier, warsNeeded, treasuryBlue, box, paidAt}` (null without a guild; `place` null while it isn't placed, `warsNeeded` the ranked wars it still needs, null once the season is over; `treasuryBlue` 0 for a guild that was gone at the payment; `box`: boxes for the members who took part). A points event (step 5e, D185): the standings of the active guilds by points; `myGuild.points` the sum of its best members, `place` null without points, beyond the first 100 counted among all guilds with more points; `myPoints` my own points, for the guild of my first points (null in other contests). `CONTEST_NOT_FOUND` also for a draft, also a cancelled one. A tournament (5f): `entries` in the order of registration `[{guild, status, position, waiting, seed, registeredAt, roster}]` (`roster` null), `myEntry` (my guild's, with its `roster`; null without one) and `bracket` `[{round, slot, guildA, guildB, winsA, winsB, winnerGuildId, startsAt, status, decidedAt}]` (empty before the seating); other contests have these null | 5e ✔, 5f ✔ |
| `PUT /social/guild/contests/{id}/entry {accountIds}` · `DELETE …` | leader or vice: register my guild's roster of a tournament, or change it, until registration closes (`playersPerSide` to + 3 members for 24 h, the first are the starters; the place in the order stays); answer: my entry as in `myEntry` · withdraw until 5 min before the start (204) | 5f ✔ |
| `POST /social/guild/contests/{id}/check-in` | leader or vice: my guild is present, from 20 to 5 min before the start; from then on until it is out it can't queue, challenge, agree or accept. Answer: my entry | 5f ✔ |

Phase 5 (contests, `guild-battles.md` §5):

| Method & path | Purpose |
|---|---|
| `GET /social/contests` · `GET /social/contests/{id}` | running, coming and the last 10 ended · rules, prizes, standings or bracket, my guild's entry (step 5d, D184) |
| `PUT /social/guild/contests/{id}/entry {accountIds}` · `DELETE …` | tournament, leader or vice: register or change the roster of `playersPerSide` to `playersPerSide` + 3 players · withdraw (step 5f, D186) |
| `POST /social/guild/contests/{id}/check-in` | tournament, leader or vice: the guild is present, from 20 to 5 min before the start (step 5f, D186) |

## Internal endpoints (`/internal/**`, blocked by nginx, `X-Internal-Token`)

Listed in `services.md` §2: battle profile, reservations, status, switches, sessions, kick, results, the guild fee
(`POST /internal/players/{id}/guild-fee`, step 3e, `guild.md` §7.1) and `/internal/events` for outbox delivery. System news
comes as the event `SystemNewsRequested` (Phase 5, D181), not through an endpoint. The game-server's endpoints:
`realtime-and-rooms.md` §10.

## Admin endpoints (`/api/v1/admin/<service>/**`)

All endpoints and their rules: `administration.md` §3 and §4. nginx allows only the IPs of the allow-list, every service checks
the role `ADMIN`, and every change is written to `admin_audit`. A game-server has no admin endpoints; it's stopped and drained
with the script `tanio`.
