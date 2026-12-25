using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading.Tasks;
using Tanio.Client.Api;

namespace Tanio.Client.Tests
{
    /// <summary>
    /// The REST client against the running dev servers through nginx (env/client.sh live; csharp-client.md §8). A new account
    /// each run. The tests run in this order and share the account.
    /// </summary>
    public static class LiveRestTests
    {
        static HttpClientTransport http;
        static MemoryTokenStore store;
        static TanioApi api;
        static string username;
        const string Password = "secret-123";

        public static void Add(List<TestCase> tests, string baseUrl)
        {
            tests.Add(new TestCase { Name = "live rest: config, register, login and me", Run = () => Start(baseUrl) });
            tests.Add(new TestCase { Name = "live rest: catalog and rules with ETag (304), news without a token", Run = Cached });
            tests.Add(new TestCase { Name = "live rest: a purchase repeated with the same Idempotency-Key", Run = Purchase });
            tests.Add(new TestCase { Name = "live rest: refresh, and paging of the login history", Run = RefreshAndPages });
            tests.Add(new TestCase { Name = "live rest: ranking and lobby calls", Run = Others });
            tests.Add(new TestCase { Name = "live rest: errors of the server arrive with their codes", Run = Refusals });
            tests.Add(new TestCase { Name = "live rest: logout ends the session", Run = Logout });
        }

        static async Task Start(string baseUrl)
        {
            http = new HttpClientTransport();
            store = new MemoryTokenStore();
            api = new TanioApi(new TanioOptions { BaseUrl = baseUrl, ClientVersion = "1.0.0", GameDataVersion = 1 }, http, store);
            ClientConfig config = await api.Config.ConfigAsync();
            Check.True(config.GameDataVersion >= 1, "the game data version");
            Check.True(config.ServerTime.HasValue && Math.Abs((config.ServerTime.Value - DateTime.UtcNow).TotalMinutes) < 5, "the server time");
            api.Options.GameDataVersion = config.GameDataVersion;
            username = "cs_" + Guid.NewGuid().ToString("N").Substring(0, 12);
            RegisterResponse registered = await api.Auth.RegisterAsync(new RegisterRequest { Username = username, Password = Password });
            Check.True(registered.AccountId > 0, "an account");
            LoginTokens login = await api.Auth.LoginAsync(new LoginRequest
            {
                Username = username,
                Password = Password,
                ClientVersion = "1.0.0",
                DeviceInfo = "Tanio.Client.Tests",
            });
            Check.Equal(registered.AccountId, login.AccountId, "the same account");
            Check.True(login.ExpiresIn > 60, "expiresIn");
            Check.Equal(login.RefreshToken, store.Load().RefreshToken, "saved");
            MyProfile me = await api.Me.MeAsync();
            Check.Equal(registered.AccountId, me.AccountId, "me");
            Check.True(me.Level >= 1, "a level");
            Check.True(me.Wallet != null, "a wallet");
        }

        static async Task Cached()
        {
            int before = Count(304);
            CatalogInfo first = await api.Shop.CatalogAsync();
            CatalogInfo second = await api.Shop.CatalogAsync();
            Check.True(first.Items.Count > 0, "items");
            Check.Equal(first.ToString(), second.ToString(), "the same catalog");
            GameRules rules = await api.Rules.RulesAsync();
            GameRules again = await api.Rules.RulesAsync();
            Check.Equal(rules.ToString(), again.ToString(), "the same rules");
            Check.Equal(before + 2, Count(304), "two 304 answers");
            NewsList news = await api.News.ListAsync("ko");
            Check.True(news.Items != null, "news");
        }

        static async Task Purchase()
        {
            CatalogInfo catalog = await api.Shop.CatalogAsync();
            WalletResponse wallet = await api.Wallet.WalletAsync();
            OfferInfo offer = catalog.Offers.Where(o => o.PriceBlue.HasValue).OrderBy(o => o.PriceBlue.Value).FirstOrDefault();
            Check.True(offer != null, "an offer for blue gems");
            var request = new PurchaseRequest { OfferId = offer.Id.Value, Currency = Currency.BLUE, ExpectedPrice = offer.PriceBlue.Value };
            string key = IdempotencyKey.New();
            if (wallet.Blue >= offer.PriceBlue.Value)
            {
                PurchaseResult bought = await api.Shop.PurchaseAsync(request, key);
                PurchaseResult repeated = await api.Shop.PurchaseAsync(request, key);
                Check.Equal(bought.PurchaseId, repeated.PurchaseId, "the same purchase");
                Check.Equal(wallet.Blue - offer.PriceBlue.Value, (await api.Wallet.WalletAsync()).Blue, "paid once");
            }
            else
            {
                for (int i = 0; i < 2; i++)
                {
                    TanioApiException e = await Check.ThrowsAsync<TanioApiException>(() => api.Shop.PurchaseAsync(request, key), "no gems");
                    Check.Equal(ErrorCodes.SHOP_INSUFFICIENT_FUNDS, e.Code, "the code, try " + i);
                    Check.Equal(409, e.HttpStatus, "the status");
                    Check.True(!string.IsNullOrEmpty(e.RequestId), "a request id");
                }
            }
        }

        static async Task RefreshAndPages()
        {
            string before = api.AccessToken;
            string refreshBefore = store.Load().RefreshToken;
            string after = await api.RefreshAsync(before);
            // the access token can be the same within one second (it has the session and the second, no id of its own)
            Check.True(store.Load().RefreshToken != refreshBefore, "a new refresh token (rotated)");
            Check.True(store.Load().AccessToken == after, "saved");
            await api.Me.MeAsync();
            await api.Auth.LoginAsync(new LoginRequest { Username = username, Password = "wrong-password", ClientVersion = "1.0.0" })
                .ContinueWith(t => { });
            await api.Auth.LoginAsync(new LoginRequest { Username = username, Password = Password, ClientVersion = "1.0.0" });
            PageResponseAccountDetailsLogin page = await api.Auth.LoginHistoryAsync(limit: 1);
            Check.Equal(1, page.Items.Count, "one row");
            Check.True(page.NextCursor.HasValue, "a next page");
            PageResponseAccountDetailsLogin next = await api.Auth.LoginHistoryAsync(limit: 1, cursor: page.NextCursor);
            Check.Equal(1, next.Items.Count, "the next row");
            Check.True(next.Items[0].ToString() != page.Items[0].ToString(), "another row");
        }

        static async Task Others()
        {
            BoardPage board = await api.Leaderboard.BoardAsync("score", mode: "FFA", period: "week", limit: 5);
            Check.True(board.Entries != null, "a leaderboard");
            StatsInfo stats = await api.Stats.MineAsync();
            Check.True(stats != null, "my stats");
            List<CardInfo> friends = await api.Friend.FriendsAsync();
            Check.Equal(0, friends.Count, "no friends yet");
            List<GuildCard> guilds = await api.Guild.SearchAsync();
            Check.True(guilds != null, "guilds");
            Catalog social = await api.Catalog.CatalogAsync();
            Check.True(social.Phrases.Count > 0, "quick-chat phrases");
            ContestViewsContestList contests = await api.Contest.ListAsync();
            Check.True(contests != null, "contests");
        }

        static async Task Refusals()
        {
            TanioApiException e = await Check.ThrowsAsync<TanioApiException>(() => api.Guild.MineAsync(), "no guild");
            Check.Equal(404, e.HttpStatus, "status of " + e.Code);
            e = await Check.ThrowsAsync<TanioApiException>(() => api.PlayerCard.CardAsync(8_000_000_000_000L), "a card that doesn't exist");
            Check.Equal(ErrorCodes.PLAYER_NOT_FOUND, e.Code, "code");
            e = await Check.ThrowsAsync<TanioApiException>(
                () => api.Auth.RegisterAsync(new RegisterRequest { Username = username, Password = Password }), "the name is taken");
            Check.Equal(409, e.HttpStatus, "status of " + e.Code);
        }

        static async Task Logout()
        {
            await api.Auth.LogoutAsync();
            Check.True(!api.IsLoggedIn, "logged out here");
            await Check.ThrowsAsync<TanioApiException>(() => api.Me.MeAsync(), "no call without a login");
            var other = new TanioApi(api.Options, http, null);
            await Check.ThrowsAsync<TanioApiException>(() => other.Auth.LoginAsync(new LoginRequest
            {
                Username = username,
                Password = "wrong-password",
                ClientVersion = "1.0.0",
            }), "a wrong password");
        }

        static int Count(int status)
        {
            lock (http.Statuses)
            {
                int count;
                http.Statuses.TryGetValue(status, out count);
                return count;
            }
        }
    }
}
