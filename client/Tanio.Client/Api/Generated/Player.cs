// Made by client/tools/gen_api.py from client/api/player.json. Don't change it here: change the Java code, write the OpenAPI
// again (OpenApiTest, -Dtanio.openapi.write=true) and run env/client.sh gen (docs/backend/csharp-client.md 4.2).

using System;
using System.Collections.Generic;
using System.Threading;
using System.Threading.Tasks;
using Tanio.Client.Json;

namespace Tanio.Client.Api
{
    public sealed partial class TanioApi
    {
        /// <summary>The calls of CannonController in player-service.</summary>
        public CannonCalls Cannon { get { return cannon ?? (cannon = new CannonCalls(this)); } }
        CannonCalls cannon;

        /// <summary>The calls of InventoryController in player-service.</summary>
        public InventoryCalls Inventory { get { return inventory ?? (inventory = new InventoryCalls(this)); } }
        InventoryCalls inventory;

        /// <summary>The calls of MeController in player-service.</summary>
        public MeCalls Me { get { return me ?? (me = new MeCalls(this)); } }
        MeCalls me;

        /// <summary>The calls of NameController in player-service.</summary>
        public NameCalls Name { get { return name ?? (name = new NameCalls(this)); } }
        NameCalls name;

        /// <summary>The calls of NewsController in player-service.</summary>
        public NewsCalls News { get { return news ?? (news = new NewsCalls(this)); } }
        NewsCalls news;

        /// <summary>The calls of PaymentController in player-service.</summary>
        public PaymentCalls Payment { get { return payment ?? (payment = new PaymentCalls(this)); } }
        PaymentCalls payment;

        /// <summary>The calls of PlayerCardController in player-service.</summary>
        public PlayerCardCalls PlayerCard { get { return playerCard ?? (playerCard = new PlayerCardCalls(this)); } }
        PlayerCardCalls playerCard;

        /// <summary>The calls of QuestController in player-service.</summary>
        public QuestCalls Quest { get { return quest ?? (quest = new QuestCalls(this)); } }
        QuestCalls quest;

        /// <summary>The calls of RewardController in player-service.</summary>
        public RewardCalls Reward { get { return reward ?? (reward = new RewardCalls(this)); } }
        RewardCalls reward;

        /// <summary>The calls of RulesController in player-service.</summary>
        public RulesCalls Rules { get { return rules ?? (rules = new RulesCalls(this)); } }
        RulesCalls rules;

        /// <summary>The calls of ShopController in player-service.</summary>
        public ShopCalls Shop { get { return shop ?? (shop = new ShopCalls(this)); } }
        ShopCalls shop;

        /// <summary>The calls of TankClassController in player-service.</summary>
        public TankClassCalls TankClass { get { return tankClass ?? (tankClass = new TankClassCalls(this)); } }
        TankClassCalls tankClass;

        /// <summary>The calls of WalletController in player-service.</summary>
        public WalletCalls Wallet { get { return wallet ?? (wallet = new WalletCalls(this)); } }
        WalletCalls wallet;
    }

    /// <summary>The calls of CannonController in player-service: api.Cannon.</summary>
    public sealed class CannonCalls
    {
        readonly TanioApi api;

        internal CannonCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>My 8 cannon features: level, bonus, and what the next level needs. 0 Max Health, 1 Health Regen, 2 Body Damage, 3 Bullet Speed, 4 Bullet Damage, 5 Reload, 6 Movement Speed, 7 Penetration</summary>
        /// <remarks>GET /api/v1/me/features</remarks>
        public Task<CannonInfo> FeaturesAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/me/features", true);
            return api.SendAsync(request, r => CannonInfo.Read(r), cancel);
        }

        /// <summary>Raise one feature by one level. Costs one feature point and gems</summary>
        /// <remarks>POST /api/v1/me/features/{feature}/upgrade (with an Idempotency-Key)</remarks>
        public Task<UpgradeResult> UpgradeAsync(int feature, UpgradeFeatureRequest body, string idempotencyKey, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/me/features/" + ApiRequest.Part(feature) + "/upgrade", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            if (string.IsNullOrEmpty(idempotencyKey)) throw new ArgumentException("an Idempotency-Key is needed");
            request.IdempotencyKey = idempotencyKey;
            return api.SendAsync(request, r => UpgradeResult.Read(r), cancel);
        }
    }

    /// <summary>The calls of InventoryController in player-service: api.Inventory.</summary>
    public sealed class InventoryCalls
    {
        readonly TanioApi api;

        internal InventoryCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>My items. The names and pictures are in the shop catalog</summary>
        /// <remarks>GET /api/v1/me/inventory</remarks>
        public Task<InventoryInfo> InventoryAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/me/inventory", true);
            return api.SendAsync(request, r => InventoryInfo.Read(r), cancel);
        }

        /// <summary>Change what I wear and take into battle. Always send everything: what is missing becomes the standard look or an empty slot</summary>
        /// <remarks>PUT /api/v1/me/loadout</remarks>
        public Task<LoadoutInfo> LoadoutAsync(LoadoutRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("PUT", "/api/v1/me/loadout", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, r => LoadoutInfo.Read(r), cancel);
        }
    }

    /// <summary>The calls of MeController in player-service: api.Me.</summary>
    public sealed class MeCalls
    {
        readonly TanioApi api;

        internal MeCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>My profile: name, level, cannon, gems and loadout</summary>
        /// <remarks>GET /api/v1/me</remarks>
        public Task<MyProfile> MeAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/me", true);
            return api.SendAsync(request, r => MyProfile.Read(r), cancel);
        }
    }

    /// <summary>The calls of NameController in player-service: api.Name.</summary>
    public sealed class NameCalls
    {
        readonly TanioApi api;

        internal NameCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>The birthday, month and day. It can be set only once</summary>
        /// <remarks>PUT /api/v1/me/birthday</remarks>
        public Task<Birthday> BirthdayAsync(BirthdayRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("PUT", "/api/v1/me/birthday", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, r => Birthday.Read(r), cancel);
        }

        /// <summary>A new nickname: 2-16 letters, digits or _. The first change at once, then every 30 days</summary>
        /// <remarks>PUT /api/v1/me/nickname</remarks>
        public Task<NameInfo> NicknameAsync(NicknameRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("PUT", "/api/v1/me/nickname", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, r => NameInfo.Read(r), cancel);
        }
    }

    /// <summary>The calls of NewsController in player-service: api.News.</summary>
    public sealed class NewsCalls
    {
        readonly TanioApi api;

        internal NewsCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>The news that is visible now, pinned first, then the newest; at most 50, without the body. lang: en or ko (English if a text is missing). With the header If-None-Match: 304 if nothing changed</summary>
        /// <remarks>GET /api/v1/news (no token)</remarks>
        public Task<NewsList> ListAsync(string lang = null, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/news", false);
            request.Query("lang", lang);
            return api.SendAsync(request, r => NewsList.Read(r), cancel);
        }

        /// <summary>One news item with its body</summary>
        /// <remarks>GET /api/v1/news/{id} (no token)</remarks>
        public Task<NewsItem> OneAsync(long id, string lang = null, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/news/" + ApiRequest.Part(id), false);
            request.Query("lang", lang);
            return api.SendAsync(request, r => NewsItem.Read(r), cancel);
        }
    }

    /// <summary>The calls of PaymentController in player-service: api.Payment.</summary>
    public sealed class PaymentCalls
    {
        readonly TanioApi api;

        internal PaymentCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>Back from the payment page: is it paid? Can be called again; gems are never given twice</summary>
        /// <remarks>POST /api/v1/payments/orders/{orderId}/confirm</remarks>
        public Task<OrderResult> ConfirmAsync(long orderId, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/payments/orders/" + ApiRequest.Part(orderId) + "/confirm", true);
            return api.SendAsync(request, r => OrderResult.Read(r), cancel);
        }

        /// <summary>Order a gem pack. Open paymentUrl; nothing is paid before that</summary>
        /// <remarks>POST /api/v1/payments/orders</remarks>
        public Task<OrderStarted> OrderAsync(OrderRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/payments/orders", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, r => OrderStarted.Read(r), cancel);
        }

        /// <summary>The gem packs. available = false: buying is switched off at the moment</summary>
        /// <remarks>GET /api/v1/payments/products</remarks>
        public Task<ProductList> ProductsAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/payments/products", true);
            return api.SendAsync(request, r => ProductList.Read(r), cancel);
        }
    }

    /// <summary>The calls of PlayerCardController in player-service: api.PlayerCard.</summary>
    public sealed class PlayerCardCalls
    {
        readonly TanioApi api;

        internal PlayerCardCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>The public card of a player: name, level, cannon, VIP level, look. The id is the account id</summary>
        /// <remarks>GET /api/v1/players/{accountId}</remarks>
        public Task<PlayerCard> CardAsync(long accountId, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/players/" + ApiRequest.Part(accountId), true);
            return api.SendAsync(request, r => PlayerCard.Read(r), cancel);
        }
    }

    /// <summary>The calls of QuestController in player-service: api.Quest.</summary>
    public sealed class QuestCalls
    {
        readonly TanioApi api;

        internal QuestCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>Claim a completed quest, with an Idempotency-Key: a repeat gets the first answer. 409 QUEST_NOT_DONE, QUEST_CLAIMED; 404 QUEST_NOT_FOUND if it isn't one of today's quests or an open overall quest</summary>
        /// <remarks>POST /api/v1/me/quests/{id}/claim (with an Idempotency-Key)</remarks>
        public Task<QuestClaimResult> ClaimAsync(long id, string idempotencyKey, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/me/quests/" + ApiRequest.Part(id) + "/claim", true);
            if (string.IsNullOrEmpty(idempotencyKey)) throw new ArgumentException("an Idempotency-Key is needed");
            request.IdempotencyKey = idempotencyKey;
            return api.SendAsync(request, r => QuestClaimResult.Read(r), cancel);
        }

        /// <summary>Today's daily quests (also claimed ones) and the open overall quests. The first call of a game day draws the daily set. target and progress are in minutes for PLAY_MINUTES. lang: en or ko (English if a text is missing)</summary>
        /// <remarks>GET /api/v1/me/quests</remarks>
        public Task<QuestsInfo> ListAsync(string lang = null, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/me/quests", true);
            request.Query("lang", lang);
            return api.SendAsync(request, r => QuestsInfo.Read(r), cancel);
        }
    }

    /// <summary>The calls of RewardController in player-service: api.Reward.</summary>
    public sealed class RewardCalls
    {
        readonly TanioApi api;

        internal RewardCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>Claim one box, with an Idempotency-Key: a repeat gets the first answer. 409 REWARD_CLAIMED if it was claimed before, REWARD_EXPIRED if it is too late</summary>
        /// <remarks>POST /api/v1/me/rewards/{id}/claim (with an Idempotency-Key)</remarks>
        public Task<ClaimResult> ClaimAsync(long id, string idempotencyKey, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/me/rewards/" + ApiRequest.Part(id) + "/claim", true);
            if (string.IsNullOrEmpty(idempotencyKey)) throw new ArgumentException("an Idempotency-Key is needed");
            request.IdempotencyKey = idempotencyKey;
            return api.SendAsync(request, r => ClaimResult.Read(r), cancel);
        }

        /// <summary>My open reward boxes, newest first, and the login calendar. Call it after each login and when a game day starts: it makes the boxes that are due (daily gift, birthday, campaigns)</summary>
        /// <remarks>GET /api/v1/me/rewards</remarks>
        public Task<RewardsInfo> OpenAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/me/rewards", true);
            return api.SendAsync(request, r => RewardsInfo.Read(r), cancel);
        }
    }

    /// <summary>The calls of RulesController in player-service: api.Rules.</summary>
    public sealed class RulesCalls
    {
        readonly TanioApi api;

        internal RulesCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>Levels, cannon features, tank classes, arena gems. With the header If-None-Match: 304 if nothing changed</summary>
        /// <remarks>GET /api/v1/progression/rules</remarks>
        public Task<GameRules> RulesAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/progression/rules", true);
            return api.SendAsync(request, r => GameRules.Read(r), cancel);
        }
    }

    /// <summary>The calls of ShopController in player-service: api.Shop.</summary>
    public sealed class ShopCalls
    {
        readonly TanioApi api;

        internal ShopCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>All items, and the offers that are on sale now. With the header If-None-Match: 304 if nothing changed</summary>
        /// <remarks>GET /api/v1/shop/catalog</remarks>
        public Task<CatalogInfo> CatalogAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/shop/catalog", true);
            return api.SendAsync(request, r => CatalogInfo.Read(r), cancel);
        }

        /// <summary>Buy an offer. Exp boxes and packages are opened at once</summary>
        /// <remarks>POST /api/v1/shop/purchase (with an Idempotency-Key)</remarks>
        public Task<PurchaseResult> PurchaseAsync(PurchaseRequest body, string idempotencyKey, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/shop/purchase", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            if (string.IsNullOrEmpty(idempotencyKey)) throw new ArgumentException("an Idempotency-Key is needed");
            request.IdempotencyKey = idempotencyKey;
            return api.SendAsync(request, r => PurchaseResult.Read(r), cancel);
        }
    }

    /// <summary>The calls of TankClassController in player-service: api.TankClass.</summary>
    public sealed class TankClassCalls
    {
        readonly TanioApi api;

        internal TankClassCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>My tank classes: unlocked, available now, free choices</summary>
        /// <remarks>GET /api/v1/me/tank-classes</remarks>
        public Task<TankClassesInfo> TankClassesAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/me/tank-classes", true);
            return api.SendAsync(request, r => TankClassesInfo.Read(r), cancel);
        }

        /// <summary>Unlock a class with a free choice. With gems: buy its offer in the shop</summary>
        /// <remarks>POST /api/v1/me/tank-classes/{classId}/unlock (with an Idempotency-Key)</remarks>
        public Task<TankClassesInfo> UnlockAsync(string classId, string idempotencyKey, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/me/tank-classes/" + ApiRequest.Part(classId) + "/unlock", true);
            if (string.IsNullOrEmpty(idempotencyKey)) throw new ArgumentException("an Idempotency-Key is needed");
            request.IdempotencyKey = idempotencyKey;
            return api.SendAsync(request, r => TankClassesInfo.Read(r), cancel);
        }
    }

    /// <summary>The calls of WalletController in player-service: api.Wallet.</summary>
    public sealed class WalletCalls
    {
        readonly TanioApi api;

        internal WalletCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>Turn red gems into blue ones. The answer has the new balances</summary>
        /// <remarks>POST /api/v1/me/wallet/convert (with an Idempotency-Key)</remarks>
        public Task<WalletInfo> ConvertAsync(ConvertRequest body, string idempotencyKey, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/me/wallet/convert", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            if (string.IsNullOrEmpty(idempotencyKey)) throw new ArgumentException("an Idempotency-Key is needed");
            request.IdempotencyKey = idempotencyKey;
            return api.SendAsync(request, r => WalletInfo.Read(r), cancel);
        }

        /// <summary>My gem history, newest first</summary>
        /// <remarks>GET /api/v1/me/wallet/history</remarks>
        public Task<PageResponseWalletEntry> HistoryAsync(int? limit = null, long? cursor = null, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/me/wallet/history", true);
            request.Query("limit", limit);
            request.Query("cursor", cursor);
            return api.SendAsync(request, r => PageResponseWalletEntry.Read(r), cancel);
        }

        /// <summary>My gems</summary>
        /// <remarks>GET /api/v1/me/wallet</remarks>
        public Task<WalletResponse> WalletAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/me/wallet", true);
            return api.SendAsync(request, r => WalletResponse.Read(r), cancel);
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class Birthday : IJsonObject
    {
        public int Day { get; set; }
        public int Month { get; set; }

        /// <summary>Reads one Birthday, or null.</summary>
        public static Birthday Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new Birthday();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "day": o.Day = r.ReadInt(); break;
                    case "month": o.Month = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("day").Long(Day);
            w.Name("month").Long(Month);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class BirthdayRequest : IJsonObject
    {
        /// <summary>(example 21)</summary>
        public int Day { get; set; }
        /// <summary>(example 7)</summary>
        public int Month { get; set; }

        /// <summary>Reads one BirthdayRequest, or null.</summary>
        public static BirthdayRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new BirthdayRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "day": o.Day = r.ReadInt(); break;
                    case "month": o.Month = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("day").Long(Day);
            w.Name("month").Long(Month);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class BoxInfo : IJsonObject
    {
        public DateTime? AvailableFrom { get; set; }
        public DateTime? ClaimedAt { get; set; }
        public DateTime? CreatedAt { get; set; }
        public DateTime? ExpiresAt { get; set; }
        public long? Id { get; set; }
        public Dictionary<string, string> Name { get; set; }
        public Reward Reward { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see SourceRaw.</summary>
        public BoxSource Source { get; set; }
        /// <summary>The text of Source as the server sent it.</summary>
        public string SourceRaw { get; set; }
        public string SourceRef { get; set; }

        /// <summary>Reads one BoxInfo, or null.</summary>
        public static BoxInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new BoxInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "availableFrom": o.AvailableFrom = r.ReadNullableDateTime(); break;
                    case "claimedAt": o.ClaimedAt = r.ReadNullableDateTime(); break;
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "expiresAt": o.ExpiresAt = r.ReadNullableDateTime(); break;
                    case "id": o.Id = r.ReadNullableLong(); break;
                    case "name": o.Name = r.ReadMap(rr => rr.ReadString()); break;
                    case "reward": o.Reward = Reward.Read(r); break;
                    case "source": o.SourceRaw = r.ReadString(); o.Source = EnumText.ParseBoxSource(o.SourceRaw); break;
                    case "sourceRef": o.SourceRef = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (AvailableFrom.HasValue) w.Name("availableFrom").DateTime(AvailableFrom.Value);
            if (ClaimedAt.HasValue) w.Name("claimedAt").DateTime(ClaimedAt.Value);
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            if (ExpiresAt.HasValue) w.Name("expiresAt").DateTime(ExpiresAt.Value);
            if (Id.HasValue) w.Name("id").Long(Id.Value);
            if (Name != null) { w.Name("name"); w.Map(Name, (ww, vv) => ww.String(vv)); }
            if (Reward != null) { w.Name("reward"); w.Object(Reward); }
            if (Source != 0 || SourceRaw != null) w.Name("source").String(Source != 0 ? EnumText.Text(Source) : SourceRaw);
            if (SourceRef != null) { w.Name("sourceRef"); w.String(SourceRef); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class CalendarInfo : IJsonObject
    {
        public bool ClaimedToday { get; set; }
        public List<Reward> Days { get; set; }
        public int LoginDays { get; set; }
        public int NextDay { get; set; }

        /// <summary>Reads one CalendarInfo, or null.</summary>
        public static CalendarInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new CalendarInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "claimedToday": o.ClaimedToday = r.ReadBool(); break;
                    case "days": o.Days = r.ReadList(rr => Reward.Read(rr)); break;
                    case "loginDays": o.LoginDays = r.ReadInt(); break;
                    case "nextDay": o.NextDay = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("claimedToday").Bool(ClaimedToday);
            if (Days != null) { w.Name("days"); w.List(Days, (ww, vv) => ww.Object(vv)); }
            w.Name("loginDays").Long(LoginDays);
            w.Name("nextDay").Long(NextDay);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class CannonInfo : IJsonObject
    {
        public List<FeatureInfo> Features { get; set; }
        public int FreeFeaturePoints { get; set; }
        public int Grade { get; set; }
        public int Level { get; set; }
        public int Stars { get; set; }

        /// <summary>Reads one CannonInfo, or null.</summary>
        public static CannonInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new CannonInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "features": o.Features = r.ReadList(rr => FeatureInfo.Read(rr)); break;
                    case "freeFeaturePoints": o.FreeFeaturePoints = r.ReadInt(); break;
                    case "grade": o.Grade = r.ReadInt(); break;
                    case "level": o.Level = r.ReadInt(); break;
                    case "stars": o.Stars = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Features != null) { w.Name("features"); w.List(Features, (ww, vv) => ww.Object(vv)); }
            w.Name("freeFeaturePoints").Long(FreeFeaturePoints);
            w.Name("grade").Long(Grade);
            w.Name("level").Long(Level);
            w.Name("stars").Long(Stars);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class CatalogInfo : IJsonObject
    {
        public List<ItemInfo> Items { get; set; }
        public List<OfferInfo> Offers { get; set; }

        /// <summary>Reads one CatalogInfo, or null.</summary>
        public static CatalogInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new CatalogInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "items": o.Items = r.ReadList(rr => ItemInfo.Read(rr)); break;
                    case "offers": o.Offers = r.ReadList(rr => OfferInfo.Read(rr)); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Items != null) { w.Name("items"); w.List(Items, (ww, vv) => ww.Object(vv)); }
            if (Offers != null) { w.Name("offers"); w.List(Offers, (ww, vv) => ww.Object(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class ClaimResult : IJsonObject
    {
        public long? BoxId { get; set; }
        public LevelInfo Level { get; set; }
        public Received Received { get; set; }
        public WalletInfo Wallet { get; set; }

        /// <summary>Reads one ClaimResult, or null.</summary>
        public static ClaimResult Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ClaimResult();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "boxId": o.BoxId = r.ReadNullableLong(); break;
                    case "level": o.Level = LevelInfo.Read(r); break;
                    case "received": o.Received = Received.Read(r); break;
                    case "wallet": o.Wallet = WalletInfo.Read(r); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (BoxId.HasValue) w.Name("boxId").Long(BoxId.Value);
            if (Level != null) { w.Name("level"); w.Object(Level); }
            if (Received != null) { w.Name("received"); w.Object(Received); }
            if (Wallet != null) { w.Name("wallet"); w.Object(Wallet); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class ConvertRequest : IJsonObject
    {
        /// <summary>What the player saw: redAmount x bluePerRed (example 500)</summary>
        public long ExpectedBlue { get; set; }
        /// <summary>(example 50)</summary>
        public long RedAmount { get; set; }

        /// <summary>Reads one ConvertRequest, or null.</summary>
        public static ConvertRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ConvertRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "expectedBlue": o.ExpectedBlue = r.ReadLong(); break;
                    case "redAmount": o.RedAmount = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("expectedBlue").Long(ExpectedBlue);
            w.Name("redAmount").Long(RedAmount);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class FeatureInfo : IJsonObject
    {
        public int BonusPct { get; set; }
        public int Feature { get; set; }
        public int Level { get; set; }
        public FeatureInfoNextLevel Next { get; set; }

        /// <summary>Reads one FeatureInfo, or null.</summary>
        public static FeatureInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new FeatureInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "bonusPct": o.BonusPct = r.ReadInt(); break;
                    case "feature": o.Feature = r.ReadInt(); break;
                    case "level": o.Level = r.ReadInt(); break;
                    case "next": o.Next = FeatureInfoNextLevel.Read(r); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("bonusPct").Long(BonusPct);
            w.Name("feature").Long(Feature);
            w.Name("level").Long(Level);
            if (Next != null) { w.Name("next"); w.Object(Next); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class FeatureInfoNextLevel : IJsonObject
    {
        public int BonusPct { get; set; }
        public int Level { get; set; }
        public long PriceBlue { get; set; }
        public long PriceRed { get; set; }
        public int RequiredGrade { get; set; }

        /// <summary>Reads one FeatureInfoNextLevel, or null.</summary>
        public static FeatureInfoNextLevel Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new FeatureInfoNextLevel();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "bonusPct": o.BonusPct = r.ReadInt(); break;
                    case "level": o.Level = r.ReadInt(); break;
                    case "priceBlue": o.PriceBlue = r.ReadLong(); break;
                    case "priceRed": o.PriceRed = r.ReadLong(); break;
                    case "requiredGrade": o.RequiredGrade = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("bonusPct").Long(BonusPct);
            w.Name("level").Long(Level);
            w.Name("priceBlue").Long(PriceBlue);
            w.Name("priceRed").Long(PriceRed);
            w.Name("requiredGrade").Long(RequiredGrade);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class GameRules : IJsonObject
    {
        public GameRulesArenaGem ArenaGem { get; set; }
        public List<GameRulesFeature> Features { get; set; }
        public List<GameRulesLevel> Levels { get; set; }
        public List<GameRulesTankClass> TankClasses { get; set; }

        /// <summary>Reads one GameRules, or null.</summary>
        public static GameRules Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GameRules();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "arenaGem": o.ArenaGem = GameRulesArenaGem.Read(r); break;
                    case "features": o.Features = r.ReadList(rr => GameRulesFeature.Read(rr)); break;
                    case "levels": o.Levels = r.ReadList(rr => GameRulesLevel.Read(rr)); break;
                    case "tankClasses": o.TankClasses = r.ReadList(rr => GameRulesTankClass.Read(rr)); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (ArenaGem != null) { w.Name("arenaGem"); w.Object(ArenaGem); }
            if (Features != null) { w.Name("features"); w.List(Features, (ww, vv) => ww.Object(vv)); }
            if (Levels != null) { w.Name("levels"); w.List(Levels, (ww, vv) => ww.Object(vv)); }
            if (TankClasses != null) { w.Name("tankClasses"); w.List(TankClasses, (ww, vv) => ww.Object(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class GameRulesArenaGem : IJsonObject
    {
        public int BluePerGem { get; set; }
        public int DailyCapBlue { get; set; }

        /// <summary>Reads one GameRulesArenaGem, or null.</summary>
        public static GameRulesArenaGem Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GameRulesArenaGem();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "bluePerGem": o.BluePerGem = r.ReadInt(); break;
                    case "dailyCapBlue": o.DailyCapBlue = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("bluePerGem").Long(BluePerGem);
            w.Name("dailyCapBlue").Long(DailyCapBlue);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class GameRulesFeature : IJsonObject
    {
        public int BonusPct { get; set; }
        public int Feature { get; set; }
        public int Level { get; set; }
        public long PriceBlue { get; set; }
        public long PriceRed { get; set; }
        public int RequiredGrade { get; set; }

        /// <summary>Reads one GameRulesFeature, or null.</summary>
        public static GameRulesFeature Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GameRulesFeature();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "bonusPct": o.BonusPct = r.ReadInt(); break;
                    case "feature": o.Feature = r.ReadInt(); break;
                    case "level": o.Level = r.ReadInt(); break;
                    case "priceBlue": o.PriceBlue = r.ReadLong(); break;
                    case "priceRed": o.PriceRed = r.ReadLong(); break;
                    case "requiredGrade": o.RequiredGrade = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("bonusPct").Long(BonusPct);
            w.Name("feature").Long(Feature);
            w.Name("level").Long(Level);
            w.Name("priceBlue").Long(PriceBlue);
            w.Name("priceRed").Long(PriceRed);
            w.Name("requiredGrade").Long(RequiredGrade);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class GameRulesLevel : IJsonObject
    {
        public int ClassChoices { get; set; }
        public long ExpToNext { get; set; }
        public int FeaturePoints { get; set; }
        public long GiftBlue { get; set; }
        public long GiftRed { get; set; }
        public int Grade { get; set; }
        public int Level { get; set; }

        /// <summary>Reads one GameRulesLevel, or null.</summary>
        public static GameRulesLevel Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GameRulesLevel();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "classChoices": o.ClassChoices = r.ReadInt(); break;
                    case "expToNext": o.ExpToNext = r.ReadLong(); break;
                    case "featurePoints": o.FeaturePoints = r.ReadInt(); break;
                    case "giftBlue": o.GiftBlue = r.ReadLong(); break;
                    case "giftRed": o.GiftRed = r.ReadLong(); break;
                    case "grade": o.Grade = r.ReadInt(); break;
                    case "level": o.Level = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("classChoices").Long(ClassChoices);
            w.Name("expToNext").Long(ExpToNext);
            w.Name("featurePoints").Long(FeaturePoints);
            w.Name("giftBlue").Long(GiftBlue);
            w.Name("giftRed").Long(GiftRed);
            w.Name("grade").Long(Grade);
            w.Name("level").Long(Level);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class GameRulesTankClass : IJsonObject
    {
        public bool Free { get; set; }
        public string Id { get; set; }
        public string Name { get; set; }
        public string Parent { get; set; }
        public int Tier { get; set; }

        /// <summary>Reads one GameRulesTankClass, or null.</summary>
        public static GameRulesTankClass Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GameRulesTankClass();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "free": o.Free = r.ReadBool(); break;
                    case "id": o.Id = r.ReadString(); break;
                    case "name": o.Name = r.ReadString(); break;
                    case "parent": o.Parent = r.ReadString(); break;
                    case "tier": o.Tier = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("free").Bool(Free);
            if (Id != null) { w.Name("id"); w.String(Id); }
            if (Name != null) { w.Name("name"); w.String(Name); }
            if (Parent != null) { w.Name("parent"); w.String(Parent); }
            w.Name("tier").Long(Tier);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class GuildInfo : IJsonObject
    {
        public long Id { get; set; }
        public int Level { get; set; }
        public string Name { get; set; }
        public string Tag { get; set; }

        /// <summary>Reads one GuildInfo, or null.</summary>
        public static GuildInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GuildInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "id": o.Id = r.ReadLong(); break;
                    case "level": o.Level = r.ReadInt(); break;
                    case "name": o.Name = r.ReadString(); break;
                    case "tag": o.Tag = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("id").Long(Id);
            w.Name("level").Long(Level);
            if (Name != null) { w.Name("name"); w.String(Name); }
            if (Tag != null) { w.Name("tag"); w.String(Tag); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class InventoryInfo : IJsonObject
    {
        public int? ExpBoxesLeftToday { get; set; }
        public List<OwnedItem> Items { get; set; }
        public Dictionary<string, int?> LimitedOffersBought { get; set; }

        /// <summary>Reads one InventoryInfo, or null.</summary>
        public static InventoryInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new InventoryInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "expBoxesLeftToday": o.ExpBoxesLeftToday = r.ReadNullableInt(); break;
                    case "items": o.Items = r.ReadList(rr => OwnedItem.Read(rr)); break;
                    case "limitedOffersBought": o.LimitedOffersBought = r.ReadMap(rr => rr.ReadNullableInt()); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (ExpBoxesLeftToday.HasValue) w.Name("expBoxesLeftToday").Long(ExpBoxesLeftToday.Value);
            if (Items != null) { w.Name("items"); w.List(Items, (ww, vv) => ww.Object(vv)); }
            if (LimitedOffersBought != null) { w.Name("limitedOffersBought"); w.Map(LimitedOffersBought, (ww, vv) => { if (vv.HasValue) ww.Long(vv.Value); else ww.Null(); }); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class ItemInfo : IJsonObject
    {
        public JsonValue Attributes { get; set; } = JsonValue.Null;
        /// <summary>Unknown if the server sent a value this client doesn't know: see CategoryRaw.</summary>
        public ItemCategory Category { get; set; }
        /// <summary>The text of Category as the server sent it.</summary>
        public string CategoryRaw { get; set; }
        public string Code { get; set; }
        public bool Enabled { get; set; }
        public long? Id { get; set; }
        public JsonValue Name { get; set; } = JsonValue.Null;
        public int RequiredLevel { get; set; }

        /// <summary>Reads one ItemInfo, or null.</summary>
        public static ItemInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ItemInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "attributes": o.Attributes = r.ReadValue(); break;
                    case "category": o.CategoryRaw = r.ReadString(); o.Category = EnumText.ParseItemCategory(o.CategoryRaw); break;
                    case "code": o.Code = r.ReadString(); break;
                    case "enabled": o.Enabled = r.ReadBool(); break;
                    case "id": o.Id = r.ReadNullableLong(); break;
                    case "name": o.Name = r.ReadValue(); break;
                    case "requiredLevel": o.RequiredLevel = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Attributes != null && !Attributes.IsNull) { w.Name("attributes"); w.Value(Attributes); }
            if (Category != 0 || CategoryRaw != null) w.Name("category").String(Category != 0 ? EnumText.Text(Category) : CategoryRaw);
            if (Code != null) { w.Name("code"); w.String(Code); }
            w.Name("enabled").Bool(Enabled);
            if (Id.HasValue) w.Name("id").Long(Id.Value);
            if (Name != null && !Name.IsNull) { w.Name("name"); w.Value(Name); }
            w.Name("requiredLevel").Long(RequiredLevel);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class LevelInfo : IJsonObject
    {
        public long Exp { get; set; }
        public long ExpToNext { get; set; }
        public int FreeClassChoices { get; set; }
        public int FreeFeaturePoints { get; set; }
        public int Grade { get; set; }
        public int Level { get; set; }

        /// <summary>Reads one LevelInfo, or null.</summary>
        public static LevelInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new LevelInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "exp": o.Exp = r.ReadLong(); break;
                    case "expToNext": o.ExpToNext = r.ReadLong(); break;
                    case "freeClassChoices": o.FreeClassChoices = r.ReadInt(); break;
                    case "freeFeaturePoints": o.FreeFeaturePoints = r.ReadInt(); break;
                    case "grade": o.Grade = r.ReadInt(); break;
                    case "level": o.Level = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("exp").Long(Exp);
            w.Name("expToNext").Long(ExpToNext);
            w.Name("freeClassChoices").Long(FreeClassChoices);
            w.Name("freeFeaturePoints").Long(FreeFeaturePoints);
            w.Name("grade").Long(Grade);
            w.Name("level").Long(Level);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class LoadoutInfo : IJsonObject
    {
        public long? AvatarId { get; set; }
        public long? CannonShapeId { get; set; }
        public long? SkinId { get; set; }
        public List<long?> Slots { get; set; }

        /// <summary>Reads one LoadoutInfo, or null.</summary>
        public static LoadoutInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new LoadoutInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "avatarId": o.AvatarId = r.ReadNullableLong(); break;
                    case "cannonShapeId": o.CannonShapeId = r.ReadNullableLong(); break;
                    case "skinId": o.SkinId = r.ReadNullableLong(); break;
                    case "slots": o.Slots = r.ReadList(rr => rr.ReadNullableLong()); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (AvatarId.HasValue) w.Name("avatarId").Long(AvatarId.Value);
            if (CannonShapeId.HasValue) w.Name("cannonShapeId").Long(CannonShapeId.Value);
            if (SkinId.HasValue) w.Name("skinId").Long(SkinId.Value);
            if (Slots != null) { w.Name("slots"); w.List(Slots, (ww, vv) => { if (vv.HasValue) ww.Long(vv.Value); else ww.Null(); }); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class LoadoutRequest : IJsonObject
    {
        /// <summary>(example 12)</summary>
        public long? AvatarId { get; set; }
        /// <summary>(example 2)</summary>
        public long? CannonShapeId { get; set; }
        /// <summary>(example 62)</summary>
        public long? SkinId { get; set; }
        /// <summary>Equipment. Always 4, null = empty (example [141, 143, null, null])</summary>
        public List<long?> Slots { get; set; }

        /// <summary>Reads one LoadoutRequest, or null.</summary>
        public static LoadoutRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new LoadoutRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "avatarId": o.AvatarId = r.ReadNullableLong(); break;
                    case "cannonShapeId": o.CannonShapeId = r.ReadNullableLong(); break;
                    case "skinId": o.SkinId = r.ReadNullableLong(); break;
                    case "slots": o.Slots = r.ReadList(rr => rr.ReadNullableLong()); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (AvatarId.HasValue) w.Name("avatarId").Long(AvatarId.Value);
            if (CannonShapeId.HasValue) w.Name("cannonShapeId").Long(CannonShapeId.Value);
            if (SkinId.HasValue) w.Name("skinId").Long(SkinId.Value);
            if (Slots != null) { w.Name("slots"); w.List(Slots, (ww, vv) => { if (vv.HasValue) ww.Long(vv.Value); else ww.Null(); }); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class MyProfile : IJsonObject
    {
        public long? AccountId { get; set; }
        public Birthday Birthday { get; set; }
        public MyProfileCannon Cannon { get; set; }
        public long Exp { get; set; }
        public long ExpToNext { get; set; }
        public int FreeClassChoices { get; set; }
        public int FreeFeaturePoints { get; set; }
        public int Grade { get; set; }
        public int Level { get; set; }
        public LoadoutInfo Loadout { get; set; }
        public DateTime? NextNicknameChange { get; set; }
        public string Nickname { get; set; }
        public string Tag { get; set; }
        public int VipLevel { get; set; }
        public WalletInfo Wallet { get; set; }

        /// <summary>Reads one MyProfile, or null.</summary>
        public static MyProfile Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new MyProfile();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadNullableLong(); break;
                    case "birthday": o.Birthday = Birthday.Read(r); break;
                    case "cannon": o.Cannon = MyProfileCannon.Read(r); break;
                    case "exp": o.Exp = r.ReadLong(); break;
                    case "expToNext": o.ExpToNext = r.ReadLong(); break;
                    case "freeClassChoices": o.FreeClassChoices = r.ReadInt(); break;
                    case "freeFeaturePoints": o.FreeFeaturePoints = r.ReadInt(); break;
                    case "grade": o.Grade = r.ReadInt(); break;
                    case "level": o.Level = r.ReadInt(); break;
                    case "loadout": o.Loadout = LoadoutInfo.Read(r); break;
                    case "nextNicknameChange": o.NextNicknameChange = r.ReadNullableDateTime(); break;
                    case "nickname": o.Nickname = r.ReadString(); break;
                    case "tag": o.Tag = r.ReadString(); break;
                    case "vipLevel": o.VipLevel = r.ReadInt(); break;
                    case "wallet": o.Wallet = WalletInfo.Read(r); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (AccountId.HasValue) w.Name("accountId").Long(AccountId.Value);
            if (Birthday != null) { w.Name("birthday"); w.Object(Birthday); }
            if (Cannon != null) { w.Name("cannon"); w.Object(Cannon); }
            w.Name("exp").Long(Exp);
            w.Name("expToNext").Long(ExpToNext);
            w.Name("freeClassChoices").Long(FreeClassChoices);
            w.Name("freeFeaturePoints").Long(FreeFeaturePoints);
            w.Name("grade").Long(Grade);
            w.Name("level").Long(Level);
            if (Loadout != null) { w.Name("loadout"); w.Object(Loadout); }
            if (NextNicknameChange.HasValue) w.Name("nextNicknameChange").DateTime(NextNicknameChange.Value);
            if (Nickname != null) { w.Name("nickname"); w.String(Nickname); }
            if (Tag != null) { w.Name("tag"); w.String(Tag); }
            w.Name("vipLevel").Long(VipLevel);
            if (Wallet != null) { w.Name("wallet"); w.Object(Wallet); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class MyProfileCannon : IJsonObject
    {
        public int Level { get; set; }
        public int Stars { get; set; }

        /// <summary>Reads one MyProfileCannon, or null.</summary>
        public static MyProfileCannon Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new MyProfileCannon();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "level": o.Level = r.ReadInt(); break;
                    case "stars": o.Stars = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("level").Long(Level);
            w.Name("stars").Long(Stars);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class NameInfo : IJsonObject
    {
        public DateTime? NextNicknameChange { get; set; }
        public string Nickname { get; set; }
        public string Tag { get; set; }

        /// <summary>Reads one NameInfo, or null.</summary>
        public static NameInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new NameInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "nextNicknameChange": o.NextNicknameChange = r.ReadNullableDateTime(); break;
                    case "nickname": o.Nickname = r.ReadString(); break;
                    case "tag": o.Tag = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (NextNicknameChange.HasValue) w.Name("nextNicknameChange").DateTime(NextNicknameChange.Value);
            if (Nickname != null) { w.Name("nickname"); w.String(Nickname); }
            if (Tag != null) { w.Name("tag"); w.String(Tag); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class NewsItem : IJsonObject
    {
        public string Body { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see CategoryRaw.</summary>
        public NewsCategory Category { get; set; }
        /// <summary>The text of Category as the server sent it.</summary>
        public string CategoryRaw { get; set; }
        public long? Id { get; set; }
        public string ImageUrl { get; set; }
        public bool Pinned { get; set; }
        public DateTime? PublishAt { get; set; }
        public string Title { get; set; }

        /// <summary>Reads one NewsItem, or null.</summary>
        public static NewsItem Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new NewsItem();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "body": o.Body = r.ReadString(); break;
                    case "category": o.CategoryRaw = r.ReadString(); o.Category = EnumText.ParseNewsCategory(o.CategoryRaw); break;
                    case "id": o.Id = r.ReadNullableLong(); break;
                    case "imageUrl": o.ImageUrl = r.ReadString(); break;
                    case "pinned": o.Pinned = r.ReadBool(); break;
                    case "publishAt": o.PublishAt = r.ReadNullableDateTime(); break;
                    case "title": o.Title = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Body != null) { w.Name("body"); w.String(Body); }
            if (Category != 0 || CategoryRaw != null) w.Name("category").String(Category != 0 ? EnumText.Text(Category) : CategoryRaw);
            if (Id.HasValue) w.Name("id").Long(Id.Value);
            if (ImageUrl != null) { w.Name("imageUrl"); w.String(ImageUrl); }
            w.Name("pinned").Bool(Pinned);
            if (PublishAt.HasValue) w.Name("publishAt").DateTime(PublishAt.Value);
            if (Title != null) { w.Name("title"); w.String(Title); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class NewsList : IJsonObject
    {
        public List<NewsItem> Items { get; set; }

        /// <summary>Reads one NewsList, or null.</summary>
        public static NewsList Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new NewsList();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "items": o.Items = r.ReadList(rr => NewsItem.Read(rr)); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Items != null) { w.Name("items"); w.List(Items, (ww, vv) => ww.Object(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class NicknameRequest : IJsonObject
    {
        /// <summary>(length 0 to 64; example "TankHero")</summary>
        public string Nickname { get; set; }

        /// <summary>Reads one NicknameRequest, or null.</summary>
        public static NicknameRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new NicknameRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "nickname": o.Nickname = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Nickname != null) { w.Name("nickname"); w.String(Nickname); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class OfferInfo : IJsonObject
    {
        public int DiscountPct { get; set; }
        public bool Enabled { get; set; }
        public DateTime? EndsAt { get; set; }
        public long? Id { get; set; }
        public long? ItemId { get; set; }
        public int? LimitPerAccount { get; set; }
        public long? PriceBlue { get; set; }
        public long? PriceRed { get; set; }
        public int Quantity { get; set; }
        public int Sort { get; set; }
        public DateTime? StartsAt { get; set; }

        /// <summary>Reads one OfferInfo, or null.</summary>
        public static OfferInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new OfferInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "discountPct": o.DiscountPct = r.ReadInt(); break;
                    case "enabled": o.Enabled = r.ReadBool(); break;
                    case "endsAt": o.EndsAt = r.ReadNullableDateTime(); break;
                    case "id": o.Id = r.ReadNullableLong(); break;
                    case "itemId": o.ItemId = r.ReadNullableLong(); break;
                    case "limitPerAccount": o.LimitPerAccount = r.ReadNullableInt(); break;
                    case "priceBlue": o.PriceBlue = r.ReadNullableLong(); break;
                    case "priceRed": o.PriceRed = r.ReadNullableLong(); break;
                    case "quantity": o.Quantity = r.ReadInt(); break;
                    case "sort": o.Sort = r.ReadInt(); break;
                    case "startsAt": o.StartsAt = r.ReadNullableDateTime(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("discountPct").Long(DiscountPct);
            w.Name("enabled").Bool(Enabled);
            if (EndsAt.HasValue) w.Name("endsAt").DateTime(EndsAt.Value);
            if (Id.HasValue) w.Name("id").Long(Id.Value);
            if (ItemId.HasValue) w.Name("itemId").Long(ItemId.Value);
            if (LimitPerAccount.HasValue) w.Name("limitPerAccount").Long(LimitPerAccount.Value);
            if (PriceBlue.HasValue) w.Name("priceBlue").Long(PriceBlue.Value);
            if (PriceRed.HasValue) w.Name("priceRed").Long(PriceRed.Value);
            w.Name("quantity").Long(Quantity);
            w.Name("sort").Long(Sort);
            if (StartsAt.HasValue) w.Name("startsAt").DateTime(StartsAt.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class OrderInfo : IJsonObject
    {
        public long? AccountId { get; set; }
        public long AmountMinor { get; set; }
        public DateTime? CreatedAt { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see CurrencyRaw.</summary>
        public Currency Currency { get; set; }
        /// <summary>The text of Currency as the server sent it.</summary>
        public string CurrencyRaw { get; set; }
        public DateTime? ExpiresAt { get; set; }
        public long Gems { get; set; }
        public long? Id { get; set; }
        public DateTime? PaidAt { get; set; }
        public string PaymentTxId { get; set; }
        public long? ProductId { get; set; }
        public string RealCurrency { get; set; }
        public DateTime? ReversedAt { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see StatusRaw.</summary>
        public OrderStatus Status { get; set; }
        /// <summary>The text of Status as the server sent it.</summary>
        public string StatusRaw { get; set; }
        public string StatusNote { get; set; }

        /// <summary>Reads one OrderInfo, or null.</summary>
        public static OrderInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new OrderInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadNullableLong(); break;
                    case "amountMinor": o.AmountMinor = r.ReadLong(); break;
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "currency": o.CurrencyRaw = r.ReadString(); o.Currency = EnumText.ParseCurrency(o.CurrencyRaw); break;
                    case "expiresAt": o.ExpiresAt = r.ReadNullableDateTime(); break;
                    case "gems": o.Gems = r.ReadLong(); break;
                    case "id": o.Id = r.ReadNullableLong(); break;
                    case "paidAt": o.PaidAt = r.ReadNullableDateTime(); break;
                    case "paymentTxId": o.PaymentTxId = r.ReadString(); break;
                    case "productId": o.ProductId = r.ReadNullableLong(); break;
                    case "realCurrency": o.RealCurrency = r.ReadString(); break;
                    case "reversedAt": o.ReversedAt = r.ReadNullableDateTime(); break;
                    case "status": o.StatusRaw = r.ReadString(); o.Status = EnumText.ParseOrderStatus(o.StatusRaw); break;
                    case "statusNote": o.StatusNote = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (AccountId.HasValue) w.Name("accountId").Long(AccountId.Value);
            w.Name("amountMinor").Long(AmountMinor);
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            if (Currency != 0 || CurrencyRaw != null) w.Name("currency").String(Currency != 0 ? EnumText.Text(Currency) : CurrencyRaw);
            if (ExpiresAt.HasValue) w.Name("expiresAt").DateTime(ExpiresAt.Value);
            w.Name("gems").Long(Gems);
            if (Id.HasValue) w.Name("id").Long(Id.Value);
            if (PaidAt.HasValue) w.Name("paidAt").DateTime(PaidAt.Value);
            if (PaymentTxId != null) { w.Name("paymentTxId"); w.String(PaymentTxId); }
            if (ProductId.HasValue) w.Name("productId").Long(ProductId.Value);
            if (RealCurrency != null) { w.Name("realCurrency"); w.String(RealCurrency); }
            if (ReversedAt.HasValue) w.Name("reversedAt").DateTime(ReversedAt.Value);
            if (Status != 0 || StatusRaw != null) w.Name("status").String(Status != 0 ? EnumText.Text(Status) : StatusRaw);
            if (StatusNote != null) { w.Name("statusNote"); w.String(StatusNote); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class OrderRequest : IJsonObject
    {
        /// <summary>(example 1)</summary>
        public long ProductId { get; set; }

        /// <summary>Reads one OrderRequest, or null.</summary>
        public static OrderRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new OrderRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "productId": o.ProductId = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("productId").Long(ProductId);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class OrderResult : IJsonObject
    {
        public OrderInfo Order { get; set; }
        public WalletInfo Wallet { get; set; }

        /// <summary>Reads one OrderResult, or null.</summary>
        public static OrderResult Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new OrderResult();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "order": o.Order = OrderInfo.Read(r); break;
                    case "wallet": o.Wallet = WalletInfo.Read(r); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Order != null) { w.Name("order"); w.Object(Order); }
            if (Wallet != null) { w.Name("wallet"); w.Object(Wallet); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class OrderStarted : IJsonObject
    {
        public OrderInfo Order { get; set; }
        public string PaymentUrl { get; set; }

        /// <summary>Reads one OrderStarted, or null.</summary>
        public static OrderStarted Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new OrderStarted();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "order": o.Order = OrderInfo.Read(r); break;
                    case "paymentUrl": o.PaymentUrl = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Order != null) { w.Name("order"); w.Object(Order); }
            if (PaymentUrl != null) { w.Name("paymentUrl"); w.String(PaymentUrl); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class OwnedItem : IJsonObject
    {
        public long? ItemId { get; set; }
        public int Quantity { get; set; }

        /// <summary>Reads one OwnedItem, or null.</summary>
        public static OwnedItem Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new OwnedItem();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "itemId": o.ItemId = r.ReadNullableLong(); break;
                    case "quantity": o.Quantity = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (ItemId.HasValue) w.Name("itemId").Long(ItemId.Value);
            w.Name("quantity").Long(Quantity);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class PageResponseWalletEntry : IJsonObject
    {
        public List<WalletEntry> Items { get; set; }
        public long? NextCursor { get; set; }

        /// <summary>Reads one PageResponseWalletEntry, or null.</summary>
        public static PageResponseWalletEntry Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PageResponseWalletEntry();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "items": o.Items = r.ReadList(rr => WalletEntry.Read(rr)); break;
                    case "nextCursor": o.NextCursor = r.ReadNullableLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Items != null) { w.Name("items"); w.List(Items, (ww, vv) => ww.Object(vv)); }
            if (NextCursor.HasValue) w.Name("nextCursor").Long(NextCursor.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class PlayerCard : IJsonObject
    {
        public long? AccountId { get; set; }
        public MyProfileCannon Cannon { get; set; }
        public int Grade { get; set; }
        public GuildInfo Guild { get; set; }
        public int Level { get; set; }
        public PlayerCardLook Look { get; set; }
        public string Nickname { get; set; }
        public string Tag { get; set; }
        public int VipLevel { get; set; }

        /// <summary>Reads one PlayerCard, or null.</summary>
        public static PlayerCard Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PlayerCard();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadNullableLong(); break;
                    case "cannon": o.Cannon = MyProfileCannon.Read(r); break;
                    case "grade": o.Grade = r.ReadInt(); break;
                    case "guild": o.Guild = GuildInfo.Read(r); break;
                    case "level": o.Level = r.ReadInt(); break;
                    case "look": o.Look = PlayerCardLook.Read(r); break;
                    case "nickname": o.Nickname = r.ReadString(); break;
                    case "tag": o.Tag = r.ReadString(); break;
                    case "vipLevel": o.VipLevel = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (AccountId.HasValue) w.Name("accountId").Long(AccountId.Value);
            if (Cannon != null) { w.Name("cannon"); w.Object(Cannon); }
            w.Name("grade").Long(Grade);
            if (Guild != null) { w.Name("guild"); w.Object(Guild); }
            w.Name("level").Long(Level);
            if (Look != null) { w.Name("look"); w.Object(Look); }
            if (Nickname != null) { w.Name("nickname"); w.String(Nickname); }
            if (Tag != null) { w.Name("tag"); w.String(Tag); }
            w.Name("vipLevel").Long(VipLevel);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class PlayerCardLook : IJsonObject
    {
        public long? AvatarId { get; set; }
        public long? CannonShapeId { get; set; }
        public long? SkinId { get; set; }

        /// <summary>Reads one PlayerCardLook, or null.</summary>
        public static PlayerCardLook Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PlayerCardLook();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "avatarId": o.AvatarId = r.ReadNullableLong(); break;
                    case "cannonShapeId": o.CannonShapeId = r.ReadNullableLong(); break;
                    case "skinId": o.SkinId = r.ReadNullableLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (AvatarId.HasValue) w.Name("avatarId").Long(AvatarId.Value);
            if (CannonShapeId.HasValue) w.Name("cannonShapeId").Long(CannonShapeId.Value);
            if (SkinId.HasValue) w.Name("skinId").Long(SkinId.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class ProductInfo : IJsonObject
    {
        public long AmountMinor { get; set; }
        public string Code { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see CurrencyRaw.</summary>
        public Currency Currency { get; set; }
        /// <summary>The text of Currency as the server sent it.</summary>
        public string CurrencyRaw { get; set; }
        public long Gems { get; set; }
        public long? Id { get; set; }
        public string RealCurrency { get; set; }

        /// <summary>Reads one ProductInfo, or null.</summary>
        public static ProductInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ProductInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "amountMinor": o.AmountMinor = r.ReadLong(); break;
                    case "code": o.Code = r.ReadString(); break;
                    case "currency": o.CurrencyRaw = r.ReadString(); o.Currency = EnumText.ParseCurrency(o.CurrencyRaw); break;
                    case "gems": o.Gems = r.ReadLong(); break;
                    case "id": o.Id = r.ReadNullableLong(); break;
                    case "realCurrency": o.RealCurrency = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("amountMinor").Long(AmountMinor);
            if (Code != null) { w.Name("code"); w.String(Code); }
            if (Currency != 0 || CurrencyRaw != null) w.Name("currency").String(Currency != 0 ? EnumText.Text(Currency) : CurrencyRaw);
            w.Name("gems").Long(Gems);
            if (Id.HasValue) w.Name("id").Long(Id.Value);
            if (RealCurrency != null) { w.Name("realCurrency"); w.String(RealCurrency); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class ProductList : IJsonObject
    {
        public bool Available { get; set; }
        public List<ProductInfo> Products { get; set; }

        /// <summary>Reads one ProductList, or null.</summary>
        public static ProductList Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ProductList();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "available": o.Available = r.ReadBool(); break;
                    case "products": o.Products = r.ReadList(rr => ProductInfo.Read(rr)); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("available").Bool(Available);
            if (Products != null) { w.Name("products"); w.List(Products, (ww, vv) => ww.Object(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class PurchaseRequest : IJsonObject
    {
        /// <summary>Unknown if the server sent a value this client doesn't know: see CurrencyRaw.</summary>
        public Currency Currency { get; set; }
        /// <summary>The text of Currency as the server sent it.</summary>
        public string CurrencyRaw { get; set; }
        /// <summary>The price that the player saw (example 20)</summary>
        public long ExpectedPrice { get; set; }
        /// <summary>(example 140)</summary>
        public long OfferId { get; set; }

        /// <summary>Reads one PurchaseRequest, or null.</summary>
        public static PurchaseRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PurchaseRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "currency": o.CurrencyRaw = r.ReadString(); o.Currency = EnumText.ParseCurrency(o.CurrencyRaw); break;
                    case "expectedPrice": o.ExpectedPrice = r.ReadLong(); break;
                    case "offerId": o.OfferId = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Currency != 0 || CurrencyRaw != null) w.Name("currency").String(Currency != 0 ? EnumText.Text(Currency) : CurrencyRaw);
            w.Name("expectedPrice").Long(ExpectedPrice);
            w.Name("offerId").Long(OfferId);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class PurchaseResult : IJsonObject
    {
        public LevelInfo Level { get; set; }
        public long? PurchaseId { get; set; }
        public Received Received { get; set; }
        public int VipLevel { get; set; }
        public WalletInfo Wallet { get; set; }

        /// <summary>Reads one PurchaseResult, or null.</summary>
        public static PurchaseResult Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PurchaseResult();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "level": o.Level = LevelInfo.Read(r); break;
                    case "purchaseId": o.PurchaseId = r.ReadNullableLong(); break;
                    case "received": o.Received = Received.Read(r); break;
                    case "vipLevel": o.VipLevel = r.ReadInt(); break;
                    case "wallet": o.Wallet = WalletInfo.Read(r); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Level != null) { w.Name("level"); w.Object(Level); }
            if (PurchaseId.HasValue) w.Name("purchaseId").Long(PurchaseId.Value);
            if (Received != null) { w.Name("received"); w.Object(Received); }
            w.Name("vipLevel").Long(VipLevel);
            if (Wallet != null) { w.Name("wallet"); w.Object(Wallet); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class QuestClaimResult : IJsonObject
    {
        public LevelInfo Level { get; set; }
        public long? QuestId { get; set; }
        public Received Received { get; set; }
        public WalletInfo Wallet { get; set; }

        /// <summary>Reads one QuestClaimResult, or null.</summary>
        public static QuestClaimResult Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new QuestClaimResult();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "level": o.Level = LevelInfo.Read(r); break;
                    case "questId": o.QuestId = r.ReadNullableLong(); break;
                    case "received": o.Received = Received.Read(r); break;
                    case "wallet": o.Wallet = WalletInfo.Read(r); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Level != null) { w.Name("level"); w.Object(Level); }
            if (QuestId.HasValue) w.Name("questId").Long(QuestId.Value);
            if (Received != null) { w.Name("received"); w.Object(Received); }
            if (Wallet != null) { w.Name("wallet"); w.Object(Wallet); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class QuestView : IJsonObject
    {
        public DateTime? ClaimedAt { get; set; }
        public string Code { get; set; }
        public DateTime? CompletedAt { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see KindRaw.</summary>
        public QuestKind Kind { get; set; }
        /// <summary>The text of Kind as the server sent it.</summary>
        public string KindRaw { get; set; }
        public string Mode { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see ObjectiveRaw.</summary>
        public QuestObjective Objective { get; set; }
        /// <summary>The text of Objective as the server sent it.</summary>
        public string ObjectiveRaw { get; set; }
        public long Progress { get; set; }
        public long? QuestId { get; set; }
        public Reward Reward { get; set; }
        public long Target { get; set; }
        public string Title { get; set; }

        /// <summary>Reads one QuestView, or null.</summary>
        public static QuestView Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new QuestView();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "claimedAt": o.ClaimedAt = r.ReadNullableDateTime(); break;
                    case "code": o.Code = r.ReadString(); break;
                    case "completedAt": o.CompletedAt = r.ReadNullableDateTime(); break;
                    case "kind": o.KindRaw = r.ReadString(); o.Kind = EnumText.ParseQuestKind(o.KindRaw); break;
                    case "mode": o.Mode = r.ReadString(); break;
                    case "objective": o.ObjectiveRaw = r.ReadString(); o.Objective = EnumText.ParseQuestObjective(o.ObjectiveRaw); break;
                    case "progress": o.Progress = r.ReadLong(); break;
                    case "questId": o.QuestId = r.ReadNullableLong(); break;
                    case "reward": o.Reward = Reward.Read(r); break;
                    case "target": o.Target = r.ReadLong(); break;
                    case "title": o.Title = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (ClaimedAt.HasValue) w.Name("claimedAt").DateTime(ClaimedAt.Value);
            if (Code != null) { w.Name("code"); w.String(Code); }
            if (CompletedAt.HasValue) w.Name("completedAt").DateTime(CompletedAt.Value);
            if (Kind != 0 || KindRaw != null) w.Name("kind").String(Kind != 0 ? EnumText.Text(Kind) : KindRaw);
            if (Mode != null) { w.Name("mode"); w.String(Mode); }
            if (Objective != 0 || ObjectiveRaw != null) w.Name("objective").String(Objective != 0 ? EnumText.Text(Objective) : ObjectiveRaw);
            w.Name("progress").Long(Progress);
            if (QuestId.HasValue) w.Name("questId").Long(QuestId.Value);
            if (Reward != null) { w.Name("reward"); w.Object(Reward); }
            w.Name("target").Long(Target);
            if (Title != null) { w.Name("title"); w.String(Title); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class QuestsInfo : IJsonObject
    {
        public List<QuestView> Daily { get; set; }
        public string Day { get; set; }
        public List<QuestView> Overall { get; set; }
        public DateTime? ResetsAt { get; set; }

        /// <summary>Reads one QuestsInfo, or null.</summary>
        public static QuestsInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new QuestsInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "daily": o.Daily = r.ReadList(rr => QuestView.Read(rr)); break;
                    case "day": o.Day = r.ReadString(); break;
                    case "overall": o.Overall = r.ReadList(rr => QuestView.Read(rr)); break;
                    case "resetsAt": o.ResetsAt = r.ReadNullableDateTime(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Daily != null) { w.Name("daily"); w.List(Daily, (ww, vv) => ww.Object(vv)); }
            if (Day != null) { w.Name("day"); w.String(Day); }
            if (Overall != null) { w.Name("overall"); w.List(Overall, (ww, vv) => ww.Object(vv)); }
            if (ResetsAt.HasValue) w.Name("resetsAt").DateTime(ResetsAt.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class Received : IJsonObject
    {
        public long Blue { get; set; }
        public long Exp { get; set; }
        public List<ReceivedItem> Items { get; set; }
        public long Red { get; set; }
        public List<string> TankClasses { get; set; }

        /// <summary>Reads one Received, or null.</summary>
        public static Received Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new Received();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "blue": o.Blue = r.ReadLong(); break;
                    case "exp": o.Exp = r.ReadLong(); break;
                    case "items": o.Items = r.ReadList(rr => ReceivedItem.Read(rr)); break;
                    case "red": o.Red = r.ReadLong(); break;
                    case "tankClasses": o.TankClasses = r.ReadList(rr => rr.ReadString()); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("blue").Long(Blue);
            w.Name("exp").Long(Exp);
            if (Items != null) { w.Name("items"); w.List(Items, (ww, vv) => ww.Object(vv)); }
            w.Name("red").Long(Red);
            if (TankClasses != null) { w.Name("tankClasses"); w.List(TankClasses, (ww, vv) => ww.String(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class ReceivedItem : IJsonObject
    {
        public long? ItemId { get; set; }
        public int Owned { get; set; }
        public int Quantity { get; set; }

        /// <summary>Reads one ReceivedItem, or null.</summary>
        public static ReceivedItem Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ReceivedItem();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "itemId": o.ItemId = r.ReadNullableLong(); break;
                    case "owned": o.Owned = r.ReadInt(); break;
                    case "quantity": o.Quantity = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (ItemId.HasValue) w.Name("itemId").Long(ItemId.Value);
            w.Name("owned").Long(Owned);
            w.Name("quantity").Long(Quantity);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class Reward : IJsonObject
    {
        public long Blue { get; set; }
        public long Exp { get; set; }
        public List<RewardItem> Items { get; set; }
        public long Red { get; set; }

        /// <summary>Reads one Reward, or null.</summary>
        public static Reward Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new Reward();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "blue": o.Blue = r.ReadLong(); break;
                    case "exp": o.Exp = r.ReadLong(); break;
                    case "items": o.Items = r.ReadList(rr => RewardItem.Read(rr)); break;
                    case "red": o.Red = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("blue").Long(Blue);
            w.Name("exp").Long(Exp);
            if (Items != null) { w.Name("items"); w.List(Items, (ww, vv) => ww.Object(vv)); }
            w.Name("red").Long(Red);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class RewardItem : IJsonObject
    {
        public string Code { get; set; }
        public int Qty { get; set; }

        /// <summary>Reads one RewardItem, or null.</summary>
        public static RewardItem Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new RewardItem();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "code": o.Code = r.ReadString(); break;
                    case "qty": o.Qty = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Code != null) { w.Name("code"); w.String(Code); }
            w.Name("qty").Long(Qty);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class RewardsInfo : IJsonObject
    {
        public List<BoxInfo> Boxes { get; set; }
        public CalendarInfo Calendar { get; set; }

        /// <summary>Reads one RewardsInfo, or null.</summary>
        public static RewardsInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new RewardsInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "boxes": o.Boxes = r.ReadList(rr => BoxInfo.Read(rr)); break;
                    case "calendar": o.Calendar = CalendarInfo.Read(r); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Boxes != null) { w.Name("boxes"); w.List(Boxes, (ww, vv) => ww.Object(vv)); }
            if (Calendar != null) { w.Name("calendar"); w.Object(Calendar); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class TankClassesInfo : IJsonObject
    {
        public List<string> Available { get; set; }
        public int FreeChoices { get; set; }
        public List<string> Unlocked { get; set; }

        /// <summary>Reads one TankClassesInfo, or null.</summary>
        public static TankClassesInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new TankClassesInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "available": o.Available = r.ReadList(rr => rr.ReadString()); break;
                    case "freeChoices": o.FreeChoices = r.ReadInt(); break;
                    case "unlocked": o.Unlocked = r.ReadList(rr => rr.ReadString()); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Available != null) { w.Name("available"); w.List(Available, (ww, vv) => ww.String(vv)); }
            w.Name("freeChoices").Long(FreeChoices);
            if (Unlocked != null) { w.Name("unlocked"); w.List(Unlocked, (ww, vv) => ww.String(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class UpgradeFeatureRequest : IJsonObject
    {
        /// <summary>Unknown if the server sent a value this client doesn't know: see CurrencyRaw.</summary>
        public Currency Currency { get; set; }
        /// <summary>The text of Currency as the server sent it.</summary>
        public string CurrencyRaw { get; set; }
        /// <summary>The price that the player saw (example 100)</summary>
        public long ExpectedPrice { get; set; }

        /// <summary>Reads one UpgradeFeatureRequest, or null.</summary>
        public static UpgradeFeatureRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new UpgradeFeatureRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "currency": o.CurrencyRaw = r.ReadString(); o.Currency = EnumText.ParseCurrency(o.CurrencyRaw); break;
                    case "expectedPrice": o.ExpectedPrice = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Currency != 0 || CurrencyRaw != null) w.Name("currency").String(Currency != 0 ? EnumText.Text(Currency) : CurrencyRaw);
            w.Name("expectedPrice").Long(ExpectedPrice);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class UpgradeResult : IJsonObject
    {
        public CannonInfo Cannon { get; set; }
        public int VipLevel { get; set; }
        public WalletInfo Wallet { get; set; }

        /// <summary>Reads one UpgradeResult, or null.</summary>
        public static UpgradeResult Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new UpgradeResult();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "cannon": o.Cannon = CannonInfo.Read(r); break;
                    case "vipLevel": o.VipLevel = r.ReadInt(); break;
                    case "wallet": o.Wallet = WalletInfo.Read(r); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Cannon != null) { w.Name("cannon"); w.Object(Cannon); }
            w.Name("vipLevel").Long(VipLevel);
            if (Wallet != null) { w.Name("wallet"); w.Object(Wallet); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class WalletEntry : IJsonObject
    {
        public long BalanceAfter { get; set; }
        public DateTime? CreatedAt { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see CurrencyRaw.</summary>
        public Currency Currency { get; set; }
        /// <summary>The text of Currency as the server sent it.</summary>
        public string CurrencyRaw { get; set; }
        public long Delta { get; set; }
        public long? Id { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see ReasonRaw.</summary>
        public WalletReason Reason { get; set; }
        /// <summary>The text of Reason as the server sent it.</summary>
        public string ReasonRaw { get; set; }
        public string RefId { get; set; }

        /// <summary>Reads one WalletEntry, or null.</summary>
        public static WalletEntry Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new WalletEntry();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "balanceAfter": o.BalanceAfter = r.ReadLong(); break;
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "currency": o.CurrencyRaw = r.ReadString(); o.Currency = EnumText.ParseCurrency(o.CurrencyRaw); break;
                    case "delta": o.Delta = r.ReadLong(); break;
                    case "id": o.Id = r.ReadNullableLong(); break;
                    case "reason": o.ReasonRaw = r.ReadString(); o.Reason = EnumText.ParseWalletReason(o.ReasonRaw); break;
                    case "refId": o.RefId = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("balanceAfter").Long(BalanceAfter);
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            if (Currency != 0 || CurrencyRaw != null) w.Name("currency").String(Currency != 0 ? EnumText.Text(Currency) : CurrencyRaw);
            w.Name("delta").Long(Delta);
            if (Id.HasValue) w.Name("id").Long(Id.Value);
            if (Reason != 0 || ReasonRaw != null) w.Name("reason").String(Reason != 0 ? EnumText.Text(Reason) : ReasonRaw);
            if (RefId != null) { w.Name("refId"); w.String(RefId); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class WalletInfo : IJsonObject
    {
        public long Blue { get; set; }
        public long Red { get; set; }

        /// <summary>Reads one WalletInfo, or null.</summary>
        public static WalletInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new WalletInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "blue": o.Blue = r.ReadLong(); break;
                    case "red": o.Red = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("blue").Long(Blue);
            w.Name("red").Long(Red);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of player-service.</summary>
    public sealed partial class WalletResponse : IJsonObject
    {
        public long Blue { get; set; }
        public int BluePerRed { get; set; }
        public long Red { get; set; }

        /// <summary>Reads one WalletResponse, or null.</summary>
        public static WalletResponse Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new WalletResponse();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "blue": o.Blue = r.ReadLong(); break;
                    case "bluePerRed": o.BluePerRed = r.ReadInt(); break;
                    case "red": o.Red = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("blue").Long(Blue);
            w.Name("bluePerRed").Long(BluePerRed);
            w.Name("red").Long(Red);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }
}
