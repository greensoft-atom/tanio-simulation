// Made by client/tools/gen_api.py from the Java sources and docs/backend/http-api.md, lobby.md. Don't change it here: change the Java code, write the OpenAPI
// again (OpenApiTest, -Dtanio.openapi.write=true) and run env/client.sh gen (docs/backend/csharp-client.md 4.2).

namespace Tanio.Client.Api
{
    /// <summary>The codes of TanioApiException.Code, as the services send them (with the HTTP status where it is known). The code is a string: a newer server may send one that isn't here.</summary>
    public static class ErrorCodes
    {
        /// <summary>409 (identity-service)</summary>
        public const string ACCOUNT_IS_ADMIN = "ACCOUNT_IS_ADMIN";
        /// <summary>404 (identity-service)</summary>
        public const string ACCOUNT_NOT_FOUND = "ACCOUNT_NOT_FOUND";
        /// <summary>409 (identity-service)</summary>
        public const string ACCOUNT_WRONG_STATUS = "ACCOUNT_WRONG_STATUS";
        /// <summary>403 (docs, identity-service, lobby-service, player-service)</summary>
        public const string AUTH_BANNED = "AUTH_BANNED";
        /// <summary>423 (docs, identity-service)</summary>
        public const string AUTH_LOCKED = "AUTH_LOCKED";
        /// <summary>401 (docs, identity-service)</summary>
        public const string AUTH_REFRESH_INVALID = "AUTH_REFRESH_INVALID";
        /// <summary>401 (docs, lobby-service, tanio-common)</summary>
        public const string AUTH_REQUIRED = "AUTH_REQUIRED";
        /// <summary>404 (docs, identity-service)</summary>
        public const string AUTH_SESSION_NOT_FOUND = "AUTH_SESSION_NOT_FOUND";
        /// <summary>429 (docs, identity-service)</summary>
        public const string AUTH_TOO_MANY_ATTEMPTS = "AUTH_TOO_MANY_ATTEMPTS";
        /// <summary>409 (docs, identity-service)</summary>
        public const string AUTH_USERNAME_TAKEN = "AUTH_USERNAME_TAKEN";
        /// <summary>401 (docs, identity-service)</summary>
        public const string AUTH_WRONG_LOGIN = "AUTH_WRONG_LOGIN";
        /// <summary>403 (docs, identity-service)</summary>
        public const string AUTH_WRONG_PASSWORD = "AUTH_WRONG_PASSWORD";
        /// <summary>400 (docs)</summary>
        public const string BAD_REQUEST = "BAD_REQUEST";
        /// <summary>409 (player-service)</summary>
        public const string BIRTHDAY_ALREADY_SET = "BIRTHDAY_ALREADY_SET";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string BLOCK_LIMIT = "BLOCK_LIMIT";
        /// <summary>404 (ranking-service)</summary>
        public const string BOARD_NOT_FOUND = "BOARD_NOT_FOUND";
        /// <summary>400 (player-service)</summary>
        public const string BOX_INVALID = "BOX_INVALID";
        /// <summary>400 (player-service)</summary>
        public const string CAMPAIGN_INVALID = "CAMPAIGN_INVALID";
        /// <summary>404 (player-service)</summary>
        public const string CAMPAIGN_NOT_FOUND = "CAMPAIGN_NOT_FOUND";
        /// <summary>429 (docs, lobby-service)</summary>
        public const string CHAT_TOO_OFTEN = "CHAT_TOO_OFTEN";
        /// <summary>409 (docs, player-service)</summary>
        public const string CLASS_ALREADY_UNLOCKED = "CLASS_ALREADY_UNLOCKED";
        /// <summary>(player-service)</summary>
        public const string CLASS_HAS_CHILDREN = "CLASS_HAS_CHILDREN";
        /// <summary>404 (docs, player-service)</summary>
        public const string CLASS_NOT_FOUND = "CLASS_NOT_FOUND";
        /// <summary>409 (docs, player-service)</summary>
        public const string CLASS_NO_CHOICE = "CLASS_NO_CHOICE";
        /// <summary>409 (docs, player-service)</summary>
        public const string CLASS_PARENT_MISSING = "CLASS_PARENT_MISSING";
        /// <summary>426 (docs, identity-service)</summary>
        public const string CLIENT_TOO_OLD = "CLIENT_TOO_OLD";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_CHECK_IN_CLOSED = "CONTEST_CHECK_IN_CLOSED";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_ENDED = "CONTEST_ENDED";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_FULL = "CONTEST_FULL";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string CONTEST_GAME_DECIDED = "CONTEST_GAME_DECIDED";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_GUILD_LEVEL = "CONTEST_GUILD_LEVEL";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_NOT_DRAFT = "CONTEST_NOT_DRAFT";
        /// <summary>404 (lobby-service)</summary>
        public const string CONTEST_NOT_ENTERED = "CONTEST_NOT_ENTERED";
        /// <summary>404 (lobby-service)</summary>
        public const string CONTEST_NOT_FOUND = "CONTEST_NOT_FOUND";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_NOT_RUNNING = "CONTEST_NOT_RUNNING";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_OFF = "CONTEST_OFF";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_REGISTRATION_CLOSED = "CONTEST_REGISTRATION_CLOSED";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_ROSTER_TAKEN = "CONTEST_ROSTER_TAKEN";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_SLOT_BYE = "CONTEST_SLOT_BYE";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_SLOT_DECIDED = "CONTEST_SLOT_DECIDED";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_SLOT_NEXT_BEGUN = "CONTEST_SLOT_NEXT_BEGUN";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_SLOT_NOT_BEGUN = "CONTEST_SLOT_NOT_BEGUN";
        /// <summary>404 (lobby-service)</summary>
        public const string CONTEST_SLOT_NOT_FOUND = "CONTEST_SLOT_NOT_FOUND";
        /// <summary>409 (lobby-service)</summary>
        public const string CONTEST_SLOT_WAITING = "CONTEST_SLOT_WAITING";
        /// <summary>404 (tanio-common)</summary>
        public const string EVENT_NOT_FOUND = "EVENT_NOT_FOUND";
        /// <summary>409 (docs, player-service)</summary>
        public const string FEATURE_GRADE_TOO_LOW = "FEATURE_GRADE_TOO_LOW";
        /// <summary>409 (docs, player-service)</summary>
        public const string FEATURE_MAX_LEVEL = "FEATURE_MAX_LEVEL";
        /// <summary>404 (docs, player-service)</summary>
        public const string FEATURE_NOT_FOUND = "FEATURE_NOT_FOUND";
        /// <summary>409 (docs, player-service)</summary>
        public const string FEATURE_NO_POINT = "FEATURE_NO_POINT";
        /// <summary>403 (docs, tanio-common)</summary>
        public const string FORBIDDEN = "FORBIDDEN";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string FRIEND_ALREADY = "FRIEND_ALREADY";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string FRIEND_LIMIT = "FRIEND_LIMIT";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string FRIEND_NOT_POSSIBLE = "FRIEND_NOT_POSSIBLE";
        /// <summary>404 (docs, lobby-service)</summary>
        public const string FRIEND_REQUEST_NOT_FOUND = "FRIEND_REQUEST_NOT_FOUND";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_ALREADY_MEMBER = "GUILD_ALREADY_MEMBER";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string GUILD_CHALLENGER_NOT_READY = "GUILD_CHALLENGER_NOT_READY";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string GUILD_CHALLENGE_GONE = "GUILD_CHALLENGE_GONE";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_CHALLENGE_LIMIT = "GUILD_CHALLENGE_LIMIT";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_CHALLENGE_NOT_YET = "GUILD_CHALLENGE_NOT_YET";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_CHALLENGE_NOW = "GUILD_CHALLENGE_NOW";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_CHALLENGE_OPEN = "GUILD_CHALLENGE_OPEN";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_CHALLENGE_SELF = "GUILD_CHALLENGE_SELF";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_CLOSED = "GUILD_CLOSED";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string GUILD_COOLDOWN = "GUILD_COOLDOWN";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string GUILD_CREATING = "GUILD_CREATING";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_FULL = "GUILD_FULL";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_INVITE_LIMIT = "GUILD_INVITE_LIMIT";
        /// <summary>404 (lobby-service)</summary>
        public const string GUILD_INVITE_NOT_FOUND = "GUILD_INVITE_NOT_FOUND";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string GUILD_IN_TOURNAMENT = "GUILD_IN_TOURNAMENT";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string GUILD_LEADER_ACTIVE = "GUILD_LEADER_ACTIVE";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_LEADER_MUST_TRANSFER = "GUILD_LEADER_MUST_TRANSFER";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string GUILD_LEVEL_TOO_LOW = "GUILD_LEVEL_TOO_LOW";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_MATCH_ENDED = "GUILD_MATCH_ENDED";
        /// <summary>404 (lobby-service)</summary>
        public const string GUILD_MATCH_NOT_FOUND = "GUILD_MATCH_NOT_FOUND";
        /// <summary>404 (lobby-service)</summary>
        public const string GUILD_MEMBER_NOT_FOUND = "GUILD_MEMBER_NOT_FOUND";
        /// <summary>400 (lobby-service)</summary>
        public const string GUILD_NAME_INVALID = "GUILD_NAME_INVALID";
        /// <summary>400 (player-service)</summary>
        public const string GUILD_NAME_NOT_ALLOWED = "GUILD_NAME_NOT_ALLOWED";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_NAME_TAKEN = "GUILD_NAME_TAKEN";
        /// <summary>404 (lobby-service)</summary>
        public const string GUILD_NONE = "GUILD_NONE";
        /// <summary>403 (docs, lobby-service)</summary>
        public const string GUILD_NOT_ALLOWED = "GUILD_NOT_ALLOWED";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_NOT_EMPTY = "GUILD_NOT_EMPTY";
        /// <summary>404 (lobby-service)</summary>
        public const string GUILD_NOT_FOUND = "GUILD_NOT_FOUND";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_PAYOUT_DAILY_CAP = "GUILD_PAYOUT_DAILY_CAP";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_PAYOUT_TOO_EARLY = "GUILD_PAYOUT_TOO_EARLY";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_PLAYER_IN_GUILD = "GUILD_PLAYER_IN_GUILD";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_REQUEST_LIMIT = "GUILD_REQUEST_LIMIT";
        /// <summary>404 (lobby-service)</summary>
        public const string GUILD_REQUEST_NOT_FOUND = "GUILD_REQUEST_NOT_FOUND";
        /// <summary>(lobby-service)</summary>
        public const string GUILD_SQUAD_BUSY = "GUILD_SQUAD_BUSY";
        /// <summary>(lobby-service)</summary>
        public const string GUILD_SQUAD_EXISTS = "GUILD_SQUAD_EXISTS";
        /// <summary>(lobby-service)</summary>
        public const string GUILD_SQUAD_FULL = "GUILD_SQUAD_FULL";
        /// <summary>(lobby-service)</summary>
        public const string GUILD_SQUAD_NONE = "GUILD_SQUAD_NONE";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_SQUAD_NOT_OPENER = "GUILD_SQUAD_NOT_OPENER";
        /// <summary>(lobby-service)</summary>
        public const string GUILD_SQUAD_PLAYING = "GUILD_SQUAD_PLAYING";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string GUILD_SQUAD_ROSTER = "GUILD_SQUAD_ROSTER";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_SQUAD_SIZE = "GUILD_SQUAD_SIZE";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_TAG_TAKEN = "GUILD_TAG_TAKEN";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_TREASURY_NOT_EMPTY = "GUILD_TREASURY_NOT_EMPTY";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_TREASURY_TOO_LOW = "GUILD_TREASURY_TOO_LOW";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_VICE_LIMIT = "GUILD_VICE_LIMIT";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string GUILD_WAR_NOT_READY = "GUILD_WAR_NOT_READY";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_WAR_QUEUE_CLOSED = "GUILD_WAR_QUEUE_CLOSED";
        /// <summary>409 (lobby-service)</summary>
        public const string GUILD_WAR_TOO_NEW = "GUILD_WAR_TOO_NEW";
        /// <summary>409 (docs, tanio-common)</summary>
        public const string IDEMPOTENCY_KEY_REUSED = "IDEMPOTENCY_KEY_REUSED";
        /// <summary>500 (docs)</summary>
        public const string INTERNAL_ERROR = "INTERNAL_ERROR";
        /// <summary>(player-service)</summary>
        public const string ITEM_CANT_BE_TAKEN = "ITEM_CANT_BE_TAKEN";
        /// <summary>404 (player-service)</summary>
        public const string ITEM_NOT_FOUND = "ITEM_NOT_FOUND";
        /// <summary>409 (docs, player-service)</summary>
        public const string ITEM_NOT_OWNED = "ITEM_NOT_OWNED";
        /// <summary>400 (docs, player-service)</summary>
        public const string LOADOUT_WRONG_ITEM = "LOADOUT_WRONG_ITEM";
        /// <summary>503 (docs, identity-service)</summary>
        public const string MAINTENANCE = "MAINTENANCE";
        /// <summary>404 (ranking-service)</summary>
        public const string MATCH_NOT_FOUND = "MATCH_NOT_FOUND";
        /// <summary>400 (player-service)</summary>
        public const string NEWS_INVALID = "NEWS_INVALID";
        /// <summary>404 (player-service)</summary>
        public const string NEWS_NOT_FOUND = "NEWS_NOT_FOUND";
        /// <summary>409 (player-service)</summary>
        public const string NICKNAME_FULL = "NICKNAME_FULL";
        /// <summary>400 (docs, player-service)</summary>
        public const string NICKNAME_INVALID = "NICKNAME_INVALID";
        /// <summary>400 (docs, player-service)</summary>
        public const string NICKNAME_NOT_ALLOWED = "NICKNAME_NOT_ALLOWED";
        /// <summary>409 (docs, player-service)</summary>
        public const string NICKNAME_TOO_SOON = "NICKNAME_TOO_SOON";
        /// <summary>(lobby-service)</summary>
        public const string NODE_FAILED = "NODE_FAILED";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string PARTY_FULL = "PARTY_FULL";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string PARTY_INVITE_GONE = "PARTY_INVITE_GONE";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string PARTY_INVITE_NOT_POSSIBLE = "PARTY_INVITE_NOT_POSSIBLE";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string PARTY_NOT_LEADER = "PARTY_NOT_LEADER";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string PARTY_NOT_READY = "PARTY_NOT_READY";
        /// <summary>400 (docs, player-service)</summary>
        public const string PAYMENT_BAD_MESSAGE = "PAYMENT_BAD_MESSAGE";
        /// <summary>401 (docs, player-service)</summary>
        public const string PAYMENT_BAD_SIGNATURE = "PAYMENT_BAD_SIGNATURE";
        /// <summary>503 (docs, player-service)</summary>
        public const string PAYMENT_OFF = "PAYMENT_OFF";
        /// <summary>404 (player-service)</summary>
        public const string PAYMENT_ORDER_NOT_FOUND = "PAYMENT_ORDER_NOT_FOUND";
        /// <summary>404 (player-service)</summary>
        public const string PAYMENT_PRODUCT_NOT_FOUND = "PAYMENT_PRODUCT_NOT_FOUND";
        /// <summary>429 (docs, player-service)</summary>
        public const string PAYMENT_TOO_MANY_ORDERS = "PAYMENT_TOO_MANY_ORDERS";
        /// <summary>503 (docs, player-service)</summary>
        public const string PAYMENT_UNAVAILABLE = "PAYMENT_UNAVAILABLE";
        /// <summary>409 (docs, player-service)</summary>
        public const string PAYMENT_WRONG_STATUS = "PAYMENT_WRONG_STATUS";
        /// <summary>404 (docs, lobby-service, player-service, ranking-service)</summary>
        public const string PLAYER_NOT_FOUND = "PLAYER_NOT_FOUND";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string PLAY_FRIEND_NOT_IN_GAME = "PLAY_FRIEND_NOT_IN_GAME";
        /// <summary>503 (docs, lobby-service)</summary>
        public const string PLAY_FRIEND_ROOM_FULL = "PLAY_FRIEND_ROOM_FULL";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string PLAY_GAME_DATA_MISMATCH = "PLAY_GAME_DATA_MISMATCH";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string PLAY_GUILD_MATCH_OVER = "PLAY_GUILD_MATCH_OVER";
        /// <summary>409 (docs, lobby-service)</summary>
        public const string PLAY_MODE_CLOSED = "PLAY_MODE_CLOSED";
        /// <summary>503 (docs, lobby-service)</summary>
        public const string PLAY_NO_ROOM = "PLAY_NO_ROOM";
        /// <summary>429 (docs, lobby-service)</summary>
        public const string PLAY_TOO_OFTEN = "PLAY_TOO_OFTEN";
        /// <summary>503 (docs, lobby-service)</summary>
        public const string PLAY_UNAVAILABLE = "PLAY_UNAVAILABLE";
        /// <summary>(player-service)</summary>
        public const string QUEST_CLAIMED = "QUEST_CLAIMED";
        /// <summary>409 (player-service)</summary>
        public const string QUEST_CODE_TAKEN = "QUEST_CODE_TAKEN";
        /// <summary>400 (player-service)</summary>
        public const string QUEST_INVALID = "QUEST_INVALID";
        /// <summary>400 (player-service)</summary>
        public const string QUEST_MODE_NOT_READY = "QUEST_MODE_NOT_READY";
        /// <summary>(player-service)</summary>
        public const string QUEST_NOT_DONE = "QUEST_NOT_DONE";
        /// <summary>404 (player-service)</summary>
        public const string QUEST_NOT_FOUND = "QUEST_NOT_FOUND";
        /// <summary>400 (player-service)</summary>
        public const string QUEST_OBJECTIVE_NOT_READY = "QUEST_OBJECTIVE_NOT_READY";
        /// <summary>413 (ranking-service)</summary>
        public const string RESULTS_TOO_MANY = "RESULTS_TOO_MANY";
        /// <summary>(player-service)</summary>
        public const string REWARD_CLAIMED = "REWARD_CLAIMED";
        /// <summary>(player-service)</summary>
        public const string REWARD_EXPIRED = "REWARD_EXPIRED";
        /// <summary>404 (player-service)</summary>
        public const string REWARD_NOT_FOUND = "REWARD_NOT_FOUND";
        /// <summary>(player-service)</summary>
        public const string REWARD_NOT_YET = "REWARD_NOT_YET";
        /// <summary>404 (tanio-common)</summary>
        public const string SETTING_NOT_FOUND = "SETTING_NOT_FOUND";
        /// <summary>400 (tanio-common)</summary>
        public const string SETTING_WRONG_TYPE = "SETTING_WRONG_TYPE";
        /// <summary>400 (tanio-common)</summary>
        public const string SETTING_WRONG_VALUE = "SETTING_WRONG_VALUE";
        /// <summary>409 (docs, player-service)</summary>
        public const string SHOP_ALREADY_OWNED = "SHOP_ALREADY_OWNED";
        /// <summary>409 (docs, player-service)</summary>
        public const string SHOP_DAILY_LIMIT = "SHOP_DAILY_LIMIT";
        /// <summary>409 (docs, player-service)</summary>
        public const string SHOP_INSUFFICIENT_FUNDS = "SHOP_INSUFFICIENT_FUNDS";
        /// <summary>409 (docs, player-service)</summary>
        public const string SHOP_LEVEL_TOO_LOW = "SHOP_LEVEL_TOO_LOW";
        /// <summary>409 (docs, player-service)</summary>
        public const string SHOP_LIMIT_REACHED = "SHOP_LIMIT_REACHED";
        /// <summary>400 (player-service)</summary>
        public const string SHOP_OFFER_INVALID = "SHOP_OFFER_INVALID";
        /// <summary>404 (docs, player-service)</summary>
        public const string SHOP_OFFER_NOT_FOUND = "SHOP_OFFER_NOT_FOUND";
        /// <summary>409 (docs, player-service)</summary>
        public const string SHOP_PRICE_CHANGED = "SHOP_PRICE_CHANGED";
        /// <summary>409 (docs, player-service)</summary>
        public const string SHOP_WRONG_CURRENCY = "SHOP_WRONG_CURRENCY";
        /// <summary>400 (docs, identity-service, lobby-service, player-service, ranking-service, tanio-common)</summary>
        public const string VALIDATION_FAILED = "VALIDATION_FAILED";
        /// <summary>409 (docs, player-service)</summary>
        public const string WALLET_CONVERT_OFF = "WALLET_CONVERT_OFF";

        // The library's own codes (csharp-client.md 4.1). An answer without our JSON has the code HTTP_<status>.

        /// <summary>The answer was not the JSON that this client expected (a newer or broken server).</summary>
        public const string BAD_ANSWER = "BAD_ANSWER";
        /// <summary>More lobby requests in one second than LobbyConnection.MaxRequestsPerSecond: the lobby would close at 20 (4429).</summary>
        public const string LOBBY_TOO_FAST = "LOBBY_TOO_FAST";

        /// <summary>The code of an answer that isn't our JSON, as nginx's own 502 page: HTTP_502.</summary>
        public static string Http(int status)
        {
            return "HTTP_" + status;
        }
    }
}
