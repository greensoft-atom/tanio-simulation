// Made by client/tools/gen_api.py from client/api/*.json (x-tanio-enum). Don't change it here: change the Java code, write the OpenAPI
// again (OpenApiTest, -Dtanio.openapi.write=true) and run env/client.sh gen (docs/backend/csharp-client.md 4.2).

namespace Tanio.Client.Api
{
    /// <summary>The Java enum BoxSource. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum BoxSource
    {
        Unknown = 0,
        DAILY_LOGIN,
        BIRTHDAY,
        CAMPAIGN,
        CONTEST,
        ADMIN,
    }

    /// <summary>The Java enum BracketStatus. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum BracketStatus
    {
        Unknown = 0,
        WAITING,
        DUE,
        PLAYING,
        DECIDED,
    }

    /// <summary>The Java enum ContestEntryStatus. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum ContestEntryStatus
    {
        Unknown = 0,
        REGISTERED,
        CHECKED_IN,
        ACTIVE,
        OUT,
    }

    /// <summary>The Java enum ContestStatus. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum ContestStatus
    {
        Unknown = 0,
        DRAFT,
        REGISTRATION,
        RUNNING,
        CLOSING,
        FINISHED,
        CANCELLED,
    }

    /// <summary>The Java enum ContestType. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum ContestType
    {
        Unknown = 0,
        SEASON,
        POINTS,
        TOURNAMENT,
    }

    /// <summary>The Java enum Currency. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum Currency
    {
        Unknown = 0,
        BLUE,
        RED,
    }

    /// <summary>The Java enum GuildChallengeStatus. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum GuildChallengeStatus
    {
        Unknown = 0,
        OPEN,
        AGREED,
        ACCEPTED,
        DECLINED,
        CANCELLED,
        EXPIRED,
    }

    /// <summary>The Java enum GuildMatchKind. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum GuildMatchKind
    {
        Unknown = 0,
        RANKED,
        CHALLENGE,
        CLASH,
        CONTEST,
    }

    /// <summary>The Java enum GuildMatchStatus. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum GuildMatchStatus
    {
        Unknown = 0,
        CREATED,
        RESERVED,
        FINISHED,
        VOID,
    }

    /// <summary>The Java enum GuildRole. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum GuildRole
    {
        Unknown = 0,
        LEADER,
        VICE,
        MEMBER,
    }

    /// <summary>The Java enum GuildStatus. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum GuildStatus
    {
        Unknown = 0,
        CREATING,
        ACTIVE,
        DISBANDED,
    }

    /// <summary>The Java enum GuildTier. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum GuildTier
    {
        Unknown = 0,
        BRONZE,
        SILVER,
        GOLD,
        PLATINUM,
        DIAMOND,
    }

    /// <summary>The Java enum ItemCategory. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum ItemCategory
    {
        Unknown = 0,
        EXP_BOX,
        CANNON_SHAPE,
        AVATAR,
        SKIN,
        EQUIPMENT,
        PACKAGE,
        TANK_CLASS,
    }

    /// <summary>The Java enum JoinPolicy. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum JoinPolicy
    {
        Unknown = 0,
        OPEN,
        REQUEST,
        CLOSED,
    }

    /// <summary>The Java enum LoginResult. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum LoginResult
    {
        Unknown = 0,
        OK,
        BAD_PASSWORD,
        UNKNOWN_USER,
        LOCKED,
        BANNED,
        MAINTENANCE,
    }

    /// <summary>The Java enum NewsCategory. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum NewsCategory
    {
        Unknown = 0,
        NOTICE,
        EVENT,
        UPDATE,
        MAINTENANCE,
    }

    /// <summary>The Java enum OrderStatus. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum OrderStatus
    {
        Unknown = 0,
        CREATED,
        PAID,
        FAILED,
        EXPIRED,
        REVIEW,
        REVERSED,
        REFUSED,
    }

    /// <summary>The Java enum QuestKind. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum QuestKind
    {
        Unknown = 0,
        DAILY,
        OVERALL,
    }

    /// <summary>The Java enum QuestObjective. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum QuestObjective
    {
        Unknown = 0,
        KILL_PLAYERS,
        DESTROY_SHAPES,
        PLAY_MINUTES,
        EARN_SCORE,
        COLLECT_GEMS,
        USE_EQUIPMENT,
        REACH_BATTLE_LEVEL,
        REACH_PLAYER_LEVEL,
        LOGIN_DAYS,
        PLAY_MATCHES,
        WIN_MATCHES,
        PLAY_GUILD_MATCHES,
        GUILD_WINS,
    }

    /// <summary>The Java enum RequestAnswerResult. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum RequestAnswerResult
    {
        Unknown = 0,
        SENT,
        FRIENDS,
    }

    /// <summary>The Java enum RuleSet. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum RuleSet
    {
        Unknown = 0,
        KILLS,
        DOMINATION,
        CLASH,
    }

    /// <summary>The Java enum StatPolicy. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum StatPolicy
    {
        Unknown = 0,
        NORMAL,
        EQUAL,
    }

    /// <summary>The Java enum TreasuryReason. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum TreasuryReason
    {
        Unknown = 0,
        MATCH,
        GUILD_MATCH,
        CONTEST,
        PAYOUT,
        ADMIN,
        DISBAND,
    }

    /// <summary>The Java enum WalletReason. Unknown: a value this client doesn't know (a newer server), or none.</summary>
    public enum WalletReason
    {
        Unknown = 0,
        PAYMENT,
        PAYMENT_REVERSAL,
        PURCHASE,
        CONVERT,
        FEATURE_UPGRADE,
        MATCH_PICKUP,
        QUEST,
        REWARD,
        LEVEL_REWARD,
        GUILD_PAYOUT,
        GUILD_CREATE,
        ADMIN,
    }

    /// <summary>The enums as the JSON text of the server, and back.</summary>
    public static class EnumText
    {
        public static BoxSource ParseBoxSource(string text)
        {
            switch (text)
            {
                case "DAILY_LOGIN": return BoxSource.DAILY_LOGIN;
                case "BIRTHDAY": return BoxSource.BIRTHDAY;
                case "CAMPAIGN": return BoxSource.CAMPAIGN;
                case "CONTEST": return BoxSource.CONTEST;
                case "ADMIN": return BoxSource.ADMIN;
                default: return BoxSource.Unknown;
            }
        }

        public static string Text(BoxSource value)
        {
            switch (value)
            {
                case BoxSource.DAILY_LOGIN: return "DAILY_LOGIN";
                case BoxSource.BIRTHDAY: return "BIRTHDAY";
                case BoxSource.CAMPAIGN: return "CAMPAIGN";
                case BoxSource.CONTEST: return "CONTEST";
                case BoxSource.ADMIN: return "ADMIN";
                default: return null;
            }
        }

        public static BracketStatus ParseBracketStatus(string text)
        {
            switch (text)
            {
                case "WAITING": return BracketStatus.WAITING;
                case "DUE": return BracketStatus.DUE;
                case "PLAYING": return BracketStatus.PLAYING;
                case "DECIDED": return BracketStatus.DECIDED;
                default: return BracketStatus.Unknown;
            }
        }

        public static string Text(BracketStatus value)
        {
            switch (value)
            {
                case BracketStatus.WAITING: return "WAITING";
                case BracketStatus.DUE: return "DUE";
                case BracketStatus.PLAYING: return "PLAYING";
                case BracketStatus.DECIDED: return "DECIDED";
                default: return null;
            }
        }

        public static ContestEntryStatus ParseContestEntryStatus(string text)
        {
            switch (text)
            {
                case "REGISTERED": return ContestEntryStatus.REGISTERED;
                case "CHECKED_IN": return ContestEntryStatus.CHECKED_IN;
                case "ACTIVE": return ContestEntryStatus.ACTIVE;
                case "OUT": return ContestEntryStatus.OUT;
                default: return ContestEntryStatus.Unknown;
            }
        }

        public static string Text(ContestEntryStatus value)
        {
            switch (value)
            {
                case ContestEntryStatus.REGISTERED: return "REGISTERED";
                case ContestEntryStatus.CHECKED_IN: return "CHECKED_IN";
                case ContestEntryStatus.ACTIVE: return "ACTIVE";
                case ContestEntryStatus.OUT: return "OUT";
                default: return null;
            }
        }

        public static ContestStatus ParseContestStatus(string text)
        {
            switch (text)
            {
                case "DRAFT": return ContestStatus.DRAFT;
                case "REGISTRATION": return ContestStatus.REGISTRATION;
                case "RUNNING": return ContestStatus.RUNNING;
                case "CLOSING": return ContestStatus.CLOSING;
                case "FINISHED": return ContestStatus.FINISHED;
                case "CANCELLED": return ContestStatus.CANCELLED;
                default: return ContestStatus.Unknown;
            }
        }

        public static string Text(ContestStatus value)
        {
            switch (value)
            {
                case ContestStatus.DRAFT: return "DRAFT";
                case ContestStatus.REGISTRATION: return "REGISTRATION";
                case ContestStatus.RUNNING: return "RUNNING";
                case ContestStatus.CLOSING: return "CLOSING";
                case ContestStatus.FINISHED: return "FINISHED";
                case ContestStatus.CANCELLED: return "CANCELLED";
                default: return null;
            }
        }

        public static ContestType ParseContestType(string text)
        {
            switch (text)
            {
                case "SEASON": return ContestType.SEASON;
                case "POINTS": return ContestType.POINTS;
                case "TOURNAMENT": return ContestType.TOURNAMENT;
                default: return ContestType.Unknown;
            }
        }

        public static string Text(ContestType value)
        {
            switch (value)
            {
                case ContestType.SEASON: return "SEASON";
                case ContestType.POINTS: return "POINTS";
                case ContestType.TOURNAMENT: return "TOURNAMENT";
                default: return null;
            }
        }

        public static Currency ParseCurrency(string text)
        {
            switch (text)
            {
                case "BLUE": return Currency.BLUE;
                case "RED": return Currency.RED;
                default: return Currency.Unknown;
            }
        }

        public static string Text(Currency value)
        {
            switch (value)
            {
                case Currency.BLUE: return "BLUE";
                case Currency.RED: return "RED";
                default: return null;
            }
        }

        public static GuildChallengeStatus ParseGuildChallengeStatus(string text)
        {
            switch (text)
            {
                case "OPEN": return GuildChallengeStatus.OPEN;
                case "AGREED": return GuildChallengeStatus.AGREED;
                case "ACCEPTED": return GuildChallengeStatus.ACCEPTED;
                case "DECLINED": return GuildChallengeStatus.DECLINED;
                case "CANCELLED": return GuildChallengeStatus.CANCELLED;
                case "EXPIRED": return GuildChallengeStatus.EXPIRED;
                default: return GuildChallengeStatus.Unknown;
            }
        }

        public static string Text(GuildChallengeStatus value)
        {
            switch (value)
            {
                case GuildChallengeStatus.OPEN: return "OPEN";
                case GuildChallengeStatus.AGREED: return "AGREED";
                case GuildChallengeStatus.ACCEPTED: return "ACCEPTED";
                case GuildChallengeStatus.DECLINED: return "DECLINED";
                case GuildChallengeStatus.CANCELLED: return "CANCELLED";
                case GuildChallengeStatus.EXPIRED: return "EXPIRED";
                default: return null;
            }
        }

        public static GuildMatchKind ParseGuildMatchKind(string text)
        {
            switch (text)
            {
                case "RANKED": return GuildMatchKind.RANKED;
                case "CHALLENGE": return GuildMatchKind.CHALLENGE;
                case "CLASH": return GuildMatchKind.CLASH;
                case "CONTEST": return GuildMatchKind.CONTEST;
                default: return GuildMatchKind.Unknown;
            }
        }

        public static string Text(GuildMatchKind value)
        {
            switch (value)
            {
                case GuildMatchKind.RANKED: return "RANKED";
                case GuildMatchKind.CHALLENGE: return "CHALLENGE";
                case GuildMatchKind.CLASH: return "CLASH";
                case GuildMatchKind.CONTEST: return "CONTEST";
                default: return null;
            }
        }

        public static GuildMatchStatus ParseGuildMatchStatus(string text)
        {
            switch (text)
            {
                case "CREATED": return GuildMatchStatus.CREATED;
                case "RESERVED": return GuildMatchStatus.RESERVED;
                case "FINISHED": return GuildMatchStatus.FINISHED;
                case "VOID": return GuildMatchStatus.VOID;
                default: return GuildMatchStatus.Unknown;
            }
        }

        public static string Text(GuildMatchStatus value)
        {
            switch (value)
            {
                case GuildMatchStatus.CREATED: return "CREATED";
                case GuildMatchStatus.RESERVED: return "RESERVED";
                case GuildMatchStatus.FINISHED: return "FINISHED";
                case GuildMatchStatus.VOID: return "VOID";
                default: return null;
            }
        }

        public static GuildRole ParseGuildRole(string text)
        {
            switch (text)
            {
                case "LEADER": return GuildRole.LEADER;
                case "VICE": return GuildRole.VICE;
                case "MEMBER": return GuildRole.MEMBER;
                default: return GuildRole.Unknown;
            }
        }

        public static string Text(GuildRole value)
        {
            switch (value)
            {
                case GuildRole.LEADER: return "LEADER";
                case GuildRole.VICE: return "VICE";
                case GuildRole.MEMBER: return "MEMBER";
                default: return null;
            }
        }

        public static GuildStatus ParseGuildStatus(string text)
        {
            switch (text)
            {
                case "CREATING": return GuildStatus.CREATING;
                case "ACTIVE": return GuildStatus.ACTIVE;
                case "DISBANDED": return GuildStatus.DISBANDED;
                default: return GuildStatus.Unknown;
            }
        }

        public static string Text(GuildStatus value)
        {
            switch (value)
            {
                case GuildStatus.CREATING: return "CREATING";
                case GuildStatus.ACTIVE: return "ACTIVE";
                case GuildStatus.DISBANDED: return "DISBANDED";
                default: return null;
            }
        }

        public static GuildTier ParseGuildTier(string text)
        {
            switch (text)
            {
                case "BRONZE": return GuildTier.BRONZE;
                case "SILVER": return GuildTier.SILVER;
                case "GOLD": return GuildTier.GOLD;
                case "PLATINUM": return GuildTier.PLATINUM;
                case "DIAMOND": return GuildTier.DIAMOND;
                default: return GuildTier.Unknown;
            }
        }

        public static string Text(GuildTier value)
        {
            switch (value)
            {
                case GuildTier.BRONZE: return "BRONZE";
                case GuildTier.SILVER: return "SILVER";
                case GuildTier.GOLD: return "GOLD";
                case GuildTier.PLATINUM: return "PLATINUM";
                case GuildTier.DIAMOND: return "DIAMOND";
                default: return null;
            }
        }

        public static ItemCategory ParseItemCategory(string text)
        {
            switch (text)
            {
                case "EXP_BOX": return ItemCategory.EXP_BOX;
                case "CANNON_SHAPE": return ItemCategory.CANNON_SHAPE;
                case "AVATAR": return ItemCategory.AVATAR;
                case "SKIN": return ItemCategory.SKIN;
                case "EQUIPMENT": return ItemCategory.EQUIPMENT;
                case "PACKAGE": return ItemCategory.PACKAGE;
                case "TANK_CLASS": return ItemCategory.TANK_CLASS;
                default: return ItemCategory.Unknown;
            }
        }

        public static string Text(ItemCategory value)
        {
            switch (value)
            {
                case ItemCategory.EXP_BOX: return "EXP_BOX";
                case ItemCategory.CANNON_SHAPE: return "CANNON_SHAPE";
                case ItemCategory.AVATAR: return "AVATAR";
                case ItemCategory.SKIN: return "SKIN";
                case ItemCategory.EQUIPMENT: return "EQUIPMENT";
                case ItemCategory.PACKAGE: return "PACKAGE";
                case ItemCategory.TANK_CLASS: return "TANK_CLASS";
                default: return null;
            }
        }

        public static JoinPolicy ParseJoinPolicy(string text)
        {
            switch (text)
            {
                case "OPEN": return JoinPolicy.OPEN;
                case "REQUEST": return JoinPolicy.REQUEST;
                case "CLOSED": return JoinPolicy.CLOSED;
                default: return JoinPolicy.Unknown;
            }
        }

        public static string Text(JoinPolicy value)
        {
            switch (value)
            {
                case JoinPolicy.OPEN: return "OPEN";
                case JoinPolicy.REQUEST: return "REQUEST";
                case JoinPolicy.CLOSED: return "CLOSED";
                default: return null;
            }
        }

        public static LoginResult ParseLoginResult(string text)
        {
            switch (text)
            {
                case "OK": return LoginResult.OK;
                case "BAD_PASSWORD": return LoginResult.BAD_PASSWORD;
                case "UNKNOWN_USER": return LoginResult.UNKNOWN_USER;
                case "LOCKED": return LoginResult.LOCKED;
                case "BANNED": return LoginResult.BANNED;
                case "MAINTENANCE": return LoginResult.MAINTENANCE;
                default: return LoginResult.Unknown;
            }
        }

        public static string Text(LoginResult value)
        {
            switch (value)
            {
                case LoginResult.OK: return "OK";
                case LoginResult.BAD_PASSWORD: return "BAD_PASSWORD";
                case LoginResult.UNKNOWN_USER: return "UNKNOWN_USER";
                case LoginResult.LOCKED: return "LOCKED";
                case LoginResult.BANNED: return "BANNED";
                case LoginResult.MAINTENANCE: return "MAINTENANCE";
                default: return null;
            }
        }

        public static NewsCategory ParseNewsCategory(string text)
        {
            switch (text)
            {
                case "NOTICE": return NewsCategory.NOTICE;
                case "EVENT": return NewsCategory.EVENT;
                case "UPDATE": return NewsCategory.UPDATE;
                case "MAINTENANCE": return NewsCategory.MAINTENANCE;
                default: return NewsCategory.Unknown;
            }
        }

        public static string Text(NewsCategory value)
        {
            switch (value)
            {
                case NewsCategory.NOTICE: return "NOTICE";
                case NewsCategory.EVENT: return "EVENT";
                case NewsCategory.UPDATE: return "UPDATE";
                case NewsCategory.MAINTENANCE: return "MAINTENANCE";
                default: return null;
            }
        }

        public static OrderStatus ParseOrderStatus(string text)
        {
            switch (text)
            {
                case "CREATED": return OrderStatus.CREATED;
                case "PAID": return OrderStatus.PAID;
                case "FAILED": return OrderStatus.FAILED;
                case "EXPIRED": return OrderStatus.EXPIRED;
                case "REVIEW": return OrderStatus.REVIEW;
                case "REVERSED": return OrderStatus.REVERSED;
                case "REFUSED": return OrderStatus.REFUSED;
                default: return OrderStatus.Unknown;
            }
        }

        public static string Text(OrderStatus value)
        {
            switch (value)
            {
                case OrderStatus.CREATED: return "CREATED";
                case OrderStatus.PAID: return "PAID";
                case OrderStatus.FAILED: return "FAILED";
                case OrderStatus.EXPIRED: return "EXPIRED";
                case OrderStatus.REVIEW: return "REVIEW";
                case OrderStatus.REVERSED: return "REVERSED";
                case OrderStatus.REFUSED: return "REFUSED";
                default: return null;
            }
        }

        public static QuestKind ParseQuestKind(string text)
        {
            switch (text)
            {
                case "DAILY": return QuestKind.DAILY;
                case "OVERALL": return QuestKind.OVERALL;
                default: return QuestKind.Unknown;
            }
        }

        public static string Text(QuestKind value)
        {
            switch (value)
            {
                case QuestKind.DAILY: return "DAILY";
                case QuestKind.OVERALL: return "OVERALL";
                default: return null;
            }
        }

        public static QuestObjective ParseQuestObjective(string text)
        {
            switch (text)
            {
                case "KILL_PLAYERS": return QuestObjective.KILL_PLAYERS;
                case "DESTROY_SHAPES": return QuestObjective.DESTROY_SHAPES;
                case "PLAY_MINUTES": return QuestObjective.PLAY_MINUTES;
                case "EARN_SCORE": return QuestObjective.EARN_SCORE;
                case "COLLECT_GEMS": return QuestObjective.COLLECT_GEMS;
                case "USE_EQUIPMENT": return QuestObjective.USE_EQUIPMENT;
                case "REACH_BATTLE_LEVEL": return QuestObjective.REACH_BATTLE_LEVEL;
                case "REACH_PLAYER_LEVEL": return QuestObjective.REACH_PLAYER_LEVEL;
                case "LOGIN_DAYS": return QuestObjective.LOGIN_DAYS;
                case "PLAY_MATCHES": return QuestObjective.PLAY_MATCHES;
                case "WIN_MATCHES": return QuestObjective.WIN_MATCHES;
                case "PLAY_GUILD_MATCHES": return QuestObjective.PLAY_GUILD_MATCHES;
                case "GUILD_WINS": return QuestObjective.GUILD_WINS;
                default: return QuestObjective.Unknown;
            }
        }

        public static string Text(QuestObjective value)
        {
            switch (value)
            {
                case QuestObjective.KILL_PLAYERS: return "KILL_PLAYERS";
                case QuestObjective.DESTROY_SHAPES: return "DESTROY_SHAPES";
                case QuestObjective.PLAY_MINUTES: return "PLAY_MINUTES";
                case QuestObjective.EARN_SCORE: return "EARN_SCORE";
                case QuestObjective.COLLECT_GEMS: return "COLLECT_GEMS";
                case QuestObjective.USE_EQUIPMENT: return "USE_EQUIPMENT";
                case QuestObjective.REACH_BATTLE_LEVEL: return "REACH_BATTLE_LEVEL";
                case QuestObjective.REACH_PLAYER_LEVEL: return "REACH_PLAYER_LEVEL";
                case QuestObjective.LOGIN_DAYS: return "LOGIN_DAYS";
                case QuestObjective.PLAY_MATCHES: return "PLAY_MATCHES";
                case QuestObjective.WIN_MATCHES: return "WIN_MATCHES";
                case QuestObjective.PLAY_GUILD_MATCHES: return "PLAY_GUILD_MATCHES";
                case QuestObjective.GUILD_WINS: return "GUILD_WINS";
                default: return null;
            }
        }

        public static RequestAnswerResult ParseRequestAnswerResult(string text)
        {
            switch (text)
            {
                case "SENT": return RequestAnswerResult.SENT;
                case "FRIENDS": return RequestAnswerResult.FRIENDS;
                default: return RequestAnswerResult.Unknown;
            }
        }

        public static string Text(RequestAnswerResult value)
        {
            switch (value)
            {
                case RequestAnswerResult.SENT: return "SENT";
                case RequestAnswerResult.FRIENDS: return "FRIENDS";
                default: return null;
            }
        }

        public static RuleSet ParseRuleSet(string text)
        {
            switch (text)
            {
                case "KILLS": return RuleSet.KILLS;
                case "DOMINATION": return RuleSet.DOMINATION;
                case "CLASH": return RuleSet.CLASH;
                default: return RuleSet.Unknown;
            }
        }

        public static string Text(RuleSet value)
        {
            switch (value)
            {
                case RuleSet.KILLS: return "KILLS";
                case RuleSet.DOMINATION: return "DOMINATION";
                case RuleSet.CLASH: return "CLASH";
                default: return null;
            }
        }

        public static StatPolicy ParseStatPolicy(string text)
        {
            switch (text)
            {
                case "NORMAL": return StatPolicy.NORMAL;
                case "EQUAL": return StatPolicy.EQUAL;
                default: return StatPolicy.Unknown;
            }
        }

        public static string Text(StatPolicy value)
        {
            switch (value)
            {
                case StatPolicy.NORMAL: return "NORMAL";
                case StatPolicy.EQUAL: return "EQUAL";
                default: return null;
            }
        }

        public static TreasuryReason ParseTreasuryReason(string text)
        {
            switch (text)
            {
                case "MATCH": return TreasuryReason.MATCH;
                case "GUILD_MATCH": return TreasuryReason.GUILD_MATCH;
                case "CONTEST": return TreasuryReason.CONTEST;
                case "PAYOUT": return TreasuryReason.PAYOUT;
                case "ADMIN": return TreasuryReason.ADMIN;
                case "DISBAND": return TreasuryReason.DISBAND;
                default: return TreasuryReason.Unknown;
            }
        }

        public static string Text(TreasuryReason value)
        {
            switch (value)
            {
                case TreasuryReason.MATCH: return "MATCH";
                case TreasuryReason.GUILD_MATCH: return "GUILD_MATCH";
                case TreasuryReason.CONTEST: return "CONTEST";
                case TreasuryReason.PAYOUT: return "PAYOUT";
                case TreasuryReason.ADMIN: return "ADMIN";
                case TreasuryReason.DISBAND: return "DISBAND";
                default: return null;
            }
        }

        public static WalletReason ParseWalletReason(string text)
        {
            switch (text)
            {
                case "PAYMENT": return WalletReason.PAYMENT;
                case "PAYMENT_REVERSAL": return WalletReason.PAYMENT_REVERSAL;
                case "PURCHASE": return WalletReason.PURCHASE;
                case "CONVERT": return WalletReason.CONVERT;
                case "FEATURE_UPGRADE": return WalletReason.FEATURE_UPGRADE;
                case "MATCH_PICKUP": return WalletReason.MATCH_PICKUP;
                case "QUEST": return WalletReason.QUEST;
                case "REWARD": return WalletReason.REWARD;
                case "LEVEL_REWARD": return WalletReason.LEVEL_REWARD;
                case "GUILD_PAYOUT": return WalletReason.GUILD_PAYOUT;
                case "GUILD_CREATE": return WalletReason.GUILD_CREATE;
                case "ADMIN": return WalletReason.ADMIN;
                default: return WalletReason.Unknown;
            }
        }

        public static string Text(WalletReason value)
        {
            switch (value)
            {
                case WalletReason.PAYMENT: return "PAYMENT";
                case WalletReason.PAYMENT_REVERSAL: return "PAYMENT_REVERSAL";
                case WalletReason.PURCHASE: return "PURCHASE";
                case WalletReason.CONVERT: return "CONVERT";
                case WalletReason.FEATURE_UPGRADE: return "FEATURE_UPGRADE";
                case WalletReason.MATCH_PICKUP: return "MATCH_PICKUP";
                case WalletReason.QUEST: return "QUEST";
                case WalletReason.REWARD: return "REWARD";
                case WalletReason.LEVEL_REWARD: return "LEVEL_REWARD";
                case WalletReason.GUILD_PAYOUT: return "GUILD_PAYOUT";
                case WalletReason.GUILD_CREATE: return "GUILD_CREATE";
                case WalletReason.ADMIN: return "ADMIN";
                default: return null;
            }
        }
    }
}
