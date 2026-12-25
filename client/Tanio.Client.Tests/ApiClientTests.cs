using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using Tanio.Client.Api;
using Tanio.Client.Json;
using Tanio.Client.Net;

namespace Tanio.Client.Tests
{
    /// <summary>The REST client against a fake transport: the token rules of http-api.md, errors, ETag, keys (csharp-client.md §8).</summary>
    public static class ApiClientTests
    {
        static readonly DateTime Start = new DateTime(2026, 12, 25, 10, 0, 0, DateTimeKind.Utc);

        public static void Add(List<TestCase> tests)
        {
            tests.Add(new TestCase { Name = "rest: login keeps and saves the tokens; calls send the token, public calls don't", Run = Login });
            tests.Add(new TestCase { Name = "rest: many calls with an expired token make one refresh, then go again", Run = OneRefresh });
            tests.Add(new TestCase { Name = "rest: a call 2 minutes before the end refreshes first", Run = RefreshBefore });
            tests.Add(new TestCase { Name = "rest: a lost refresh answer sends the same refresh token again", Run = LostRefreshAnswer });
            tests.Add(new TestCase { Name = "rest: AUTH_REFRESH_INVALID logs out", Run = RefreshInvalid });
            tests.Add(new TestCase { Name = "rest: CLIENT_TOO_OLD and MAINTENANCE at a refresh keep the tokens", Run = RefreshRefused });
            tests.Add(new TestCase { Name = "rest: errors of the server, of nginx and without an answer", Run = Errors });
            tests.Add(new TestCase { Name = "rest: a GET with an ETag sends If-None-Match and a 304 gives the kept answer", Run = ETags });
            tests.Add(new TestCase { Name = "rest: Idempotency-Key, path parts and the query are sent right", Run = Requests });
            tests.Add(new TestCase { Name = "rest: logout forgets the tokens, also when the session is gone", Run = Logout });
            tests.Add(new TestCase { Name = "rest: a login during a refresh is not overwritten, the call of the old account isn't sent", Run = LoginDuringRefresh });
            tests.Add(new TestCase { Name = "rest: deleting the account forgets the tokens only when it worked", Run = DeleteAccount });
            tests.Add(new TestCase { Name = "rest: a 304 gives the kept answer also if the cache was cleared meanwhile", Run = ETagCacheCleared });
            tests.Add(new TestCase { Name = "rest: a refresh answered by nginx (502) is sent again with the same token", Run = RefreshNginxError });
            tests.Add(new TestCase { Name = "rest: a cancelled call stops waiting for a refresh, the refresh is kept", Run = CancelDuringRefresh });
            tests.Add(new TestCase { Name = "rest: a logout during a refresh: the waiting call fails, nothing is saved", Run = LogoutDuringRefresh });
            tests.Add(new TestCase { Name = "rest: a new login doesn't wait for the refresh of the old session", Run = NewLoginOwnRefresh });
            tests.Add(new TestCase { Name = "rest: the store gets the tokens of now on the main thread, in any order", Run = MainThreadStore });
            tests.Add(new TestCase { Name = "rest: the app's version is needed and checked, the bodies get it; a transport's timeout", Run = Versions });
        }

        sealed class Setup
        {
            public readonly FakeHttp Http = new FakeHttp();
            public readonly MemoryTokenStore Store = new MemoryTokenStore();
            public readonly TanioApi Api;
            public DateTime Now = Start;

            public Setup(bool loggedIn = true)
            {
                if (loggedIn)
                {
                    Store.Save(new TokenSet { AccessToken = "a1", RefreshToken = "r1", AccessExpiresAt = Start.AddMinutes(30), AccountId = 42 });
                }
                Api = new TanioApi(new TanioOptions { BaseUrl = "https://game.test", ClientVersion = "1.2.3", GameDataVersion = 7 }, Http, Store);
                Api.Clock = () => Now;
                Api.RefreshRetryDelays = new[] { TimeSpan.Zero, TimeSpan.Zero };
            }
        }

        static string Auth(HttpRequestData r)
        {
            string value;
            return r.Headers.TryGetValue("Authorization", out value) ? value : null;
        }

        static async Task Login()
        {
            var t = new Setup(false);
            t.Http.Handle = r =>
            {
                if (r.Url.EndsWith("/auth/login")) return FakeHttp.Json(200, FakeHttp.Tokens("a1", "r1"));
                if (r.Url.EndsWith("/config")) return FakeHttp.Json(200, "{'minClientVersion':'1.0.0','maintenance':false,'gameDataVersion':7}");
                return FakeHttp.Json(200, "{'accountId':42,'nickname':'Hero'}");
            };
            await Check.ThrowsAsync<TanioApiException>(() => t.Api.Me.MeAsync(), "a call before the login");
            Check.Equal(0, t.Http.Requests.Count, "nothing sent before the login");
            ClientConfig config = await t.Api.Config.ConfigAsync();
            Check.Equal(7, config.GameDataVersion, "config");
            var tokensChanged = 0;
            t.Api.TokensChanged += () => tokensChanged++;
            LoginTokens login = await t.Api.Auth.LoginAsync(new LoginRequest { Username = "hero", Password = "secret-123", ClientVersion = "1.2.3" });
            Check.Equal("a1", login.AccessToken, "the answer");
            Check.True(t.Api.IsLoggedIn, "logged in");
            Check.Equal(42L, t.Api.AccountId, "the account");
            Check.Equal("r1", t.Store.Load().RefreshToken, "saved at once");
            Check.Equal(Start.AddSeconds(1800), t.Store.Load().AccessExpiresAt, "the end of the token");
            Check.Equal(1, tokensChanged, "TokensChanged");
            MyProfile me = await t.Api.Me.MeAsync();
            Check.Equal("Hero", me.Nickname, "me");
            Check.Equal(null, Auth(t.Http.Requests[0]), "config without a token");
            Check.Equal(null, Auth(t.Http.Requests[1]), "login without a token");
            Check.Equal("Bearer a1", Auth(t.Http.Requests[2]), "me with the token");
            Check.True(t.Http.Requests[1].Body.Contains("\"username\":\"hero\""), "the body: " + t.Http.Requests[1].Body);
            Check.Equal("application/json; charset=utf-8", t.Http.Requests[1].Headers["Content-Type"], "the content type");
        }

        static async Task OneRefresh()
        {
            var t = new Setup();
            var refreshAnswer = new TaskCompletionSource<HttpResponseData>();
            t.Http.Handle = r =>
            {
                if (r.Url.EndsWith("/auth/refresh")) return refreshAnswer.Task;
                return Auth(r) == "Bearer a2" ? FakeHttp.Json(200, "{'accountId':42}") : FakeHttp.Error(401, "AUTH_REQUIRED");
            };
            Task<MyProfile>[] calls = Enumerable.Range(0, 5).Select(i => t.Api.Me.MeAsync()).ToArray();
            await WaitFor(() => t.Http.Count("/auth/refresh") == 1, "the refresh");
            await Task.Delay(50);
            var answer = new HttpResponseData { Status = 200, Body = FakeHttp.Tokens("a2", "r2").Replace('\'', '"') };
            refreshAnswer.SetResult(answer);
            await Task.WhenAll(calls);
            Check.Equal(1, t.Http.Count("/auth/refresh"), "one refresh for five calls");
            Check.Equal(10, t.Http.Count("/me"), "each call twice");
            Check.True(t.Http.Requests.First(r => r.Url.EndsWith("/auth/refresh")).Body.Contains("\"refreshToken\":\"r1\""), "with r1");
            Check.True(t.Http.Requests.First(r => r.Url.EndsWith("/auth/refresh")).Body.Contains("\"clientVersion\":\"1.2.3\""), "and the version");
            Check.Equal("r2", t.Store.Load().RefreshToken, "the new pair saved");
        }

        static async Task RefreshBefore()
        {
            var t = new Setup();
            t.Now = Start.AddMinutes(28).AddSeconds(30);
            t.Http.Handle = r => r.Url.EndsWith("/auth/refresh") ? FakeHttp.Json(200, FakeHttp.Tokens("a2", "r2"))
                : FakeHttp.Json(200, "{'accountId':42}");
            await t.Api.Me.MeAsync();
            Check.Equal("/auth/refresh", t.Http.Requests[0].Url.Substring(t.Http.Requests[0].Url.Length - 13), "the refresh first");
            Check.Equal("Bearer a2", Auth(t.Http.Requests[1]), "then the call with the new token");
            Check.Equal("a2", await t.Api.FreshAccessTokenAsync(), "fresh enough now");
            Check.Equal(1, t.Http.Count("/auth/refresh"), "no second refresh");
        }

        static async Task LostRefreshAnswer()
        {
            var t = new Setup();
            int tries = 0;
            t.Http.Handle = r =>
            {
                if (r.Url.EndsWith("/auth/refresh"))
                {
                    if (++tries == 1) throw new TanioNetworkException("lost");
                    return FakeHttp.Json(200, FakeHttp.Tokens("a2", "r2"));
                }
                return Auth(r) == "Bearer a2" ? FakeHttp.Json(200, "{}") : FakeHttp.Error(401, "AUTH_REQUIRED");
            };
            await t.Api.Me.MeAsync();
            List<HttpRequestData> refreshes = t.Http.Requests.Where(r => r.Url.EndsWith("/auth/refresh")).ToList();
            Check.Equal(2, refreshes.Count, "two tries");
            Check.Equal(refreshes[0].Body, refreshes[1].Body, "the same refresh token");
            Check.Equal("r2", t.Store.Load().RefreshToken, "the new pair");

            var u = new Setup();
            u.Http.Handle = r =>
            {
                if (r.Url.EndsWith("/auth/refresh")) throw new TanioNetworkException("no network");
                return FakeHttp.Error(401, "AUTH_REQUIRED");
            };
            await Check.ThrowsAsync<TanioNetworkException>(() => u.Api.Me.MeAsync(), "no network at all");
            Check.Equal(3, u.Http.Count("/auth/refresh"), "three tries");
            Check.True(u.Api.IsLoggedIn, "still logged in (rule 5)");
        }

        static async Task RefreshInvalid()
        {
            var t = new Setup();
            int loggedOut = 0;
            t.Api.LoggedOut += () => loggedOut++;
            t.Http.Handle = r => r.Url.EndsWith("/auth/refresh") ? FakeHttp.Error(401, "AUTH_REFRESH_INVALID") : FakeHttp.Error(401, "AUTH_REQUIRED");
            TanioApiException e = await Check.ThrowsAsync<TanioApiException>(() => t.Api.Me.MeAsync(), "the call");
            Check.Equal(ErrorCodes.AUTH_REFRESH_INVALID, e.Code, "the code");
            Check.Equal(1, loggedOut, "LoggedOut");
            Check.True(!t.Api.IsLoggedIn, "logged out");
            Check.Equal(null, t.Store.Load(), "the store is empty");
        }

        static async Task RefreshRefused()
        {
            foreach (string code in new[] { "CLIENT_TOO_OLD", "MAINTENANCE", "INTERNAL_ERROR" })
            {
                var t = new Setup();
                int update = 0, maintenance = 0, loggedOut = 0;
                t.Api.UpdateNeeded += x => update++;
                t.Api.Maintenance += x => maintenance++;
                t.Api.LoggedOut += () => loggedOut++;
                int status = code == "CLIENT_TOO_OLD" ? 426 : code == "MAINTENANCE" ? 503 : 500;
                t.Http.Handle = r => r.Url.EndsWith("/auth/refresh") ? FakeHttp.Error(status, code) : FakeHttp.Error(401, "AUTH_REQUIRED");
                TanioApiException e = await Check.ThrowsAsync<TanioApiException>(() => t.Api.Me.MeAsync(), code);
                Check.Equal(code, e.Code, "the call throws the code of the refresh");
                Check.Equal(code == "CLIENT_TOO_OLD" ? 1 : 0, update, "UpdateNeeded after " + code);
                Check.Equal(code == "MAINTENANCE" ? 1 : 0, maintenance, "Maintenance after " + code);
                Check.Equal(0, loggedOut, "not logged out after " + code);
                Check.Equal("r1", t.Store.Load().RefreshToken, "the tokens stay after " + code);
            }
        }

        static async Task Errors()
        {
            var t = new Setup();
            t.Http.Handle = r => FakeHttp.Json(409, "{'error':{'code':'SHOP_INSUFFICIENT_FUNDS','message':'Not enough','requestId':'abc'}}");
            TanioApiException e = await Check.ThrowsAsync<TanioApiException>(() => t.Api.Wallet.WalletAsync(), "a refusal");
            Check.Equal(409, e.HttpStatus, "status");
            Check.Equal("SHOP_INSUFFICIENT_FUNDS", e.Code, "code");
            Check.Equal("Not enough", e.ServerMessage, "message");
            Check.Equal("abc", e.RequestId, "request id");

            t.Http.Handle = r => FakeHttp.Json(502, "<html><body>502 Bad Gateway</body></html>", "X-Request-Id", "n-1");
            e = await Check.ThrowsAsync<TanioApiException>(() => t.Api.Wallet.WalletAsync(), "nginx");
            Check.Equal("HTTP_502", e.Code, "nginx's page");
            Check.Equal("n-1", e.RequestId, "the request id of nginx");

            t.Http.Handle = r => FakeHttp.Json(429, "");
            e = await Check.ThrowsAsync<TanioApiException>(() => t.Api.Wallet.WalletAsync(), "too many");
            Check.Equal("HTTP_429", e.Code, "an empty 429");

            t.Http.Handle = r => FakeHttp.Json(200, "{'blue': oops}");
            e = await Check.ThrowsAsync<TanioApiException>(() => t.Api.Wallet.WalletAsync(), "broken JSON");
            Check.Equal("BAD_ANSWER", e.Code, "an answer that isn't JSON");

            t.Http.Handle = r => { throw new InvalidOperationException("socket closed"); };
            await Check.ThrowsAsync<TanioNetworkException>(() => t.Api.Wallet.WalletAsync(), "no answer");

            t.Http.Handle = r => FakeHttp.Json(409, "{'error':{'code':'PARTY_NOT_READY','message':'x','accountIds':[5,6]}}");
            e = await Check.ThrowsAsync<TanioApiException>(() => t.Api.Wallet.WalletAsync(), "extra data");
            Check.Equal(6L, e.Details["accountIds"][1].AsLong(), "the error's extra fields");
        }

        static async Task ETags()
        {
            var t = new Setup();
            t.Http.Handle = r =>
            {
                string tag;
                if (r.Headers.TryGetValue("If-None-Match", out tag) && tag == "\"v1\"") return FakeHttp.Json(304, "");
                return FakeHttp.Json(200, "{'items':[{'id':7,'code':'SKIN_RED'}],'offers':[]}", "ETag", "\"v1\"");
            };
            CatalogInfo first = await t.Api.Shop.CatalogAsync();
            CatalogInfo second = await t.Api.Shop.CatalogAsync();
            Check.True(!t.Http.Requests[0].Headers.ContainsKey("If-None-Match"), "the first without If-None-Match");
            Check.Equal("\"v1\"", t.Http.Requests[1].Headers["If-None-Match"], "the second with it");
            Check.Equal(first.ToString(), second.ToString(), "the kept answer");
            Check.Equal(7L, second.Items[0].Id, "with its items");

            t.Http.Handle = r => FakeHttp.Json(304, "");
            await Check.ThrowsAsync<TanioApiException>(() => t.Api.Rules.RulesAsync(), "a 304 without a kept answer is an error");
        }

        static async Task Requests()
        {
            var t = new Setup();
            t.Http.Handle = r => FakeHttp.Json(200, r.Url.Contains("/search") ? "[]" : "{}");
            string key = IdempotencyKey.New();
            await t.Api.Quest.ClaimAsync(17, key);
            Check.Equal(key, t.Http.Requests[0].Headers["Idempotency-Key"], "the key");
            Check.Equal("https://game.test/api/v1/me/quests/17/claim", t.Http.Requests[0].Url, "the path");
            Check.Throws<ArgumentException>(() => t.Api.Quest.ClaimAsync(17, ""), "no key");
            await t.Api.Friend.SearchAsync("a b&c/한");
            Check.Equal("https://game.test/api/v1/social/players/search?q=a%20b%26c%2F%ED%95%9C", t.Http.Requests[1].Url, "the query");
            await t.Api.Wallet.HistoryAsync(limit: 10, cursor: 99);
            Check.Equal("https://game.test/api/v1/me/wallet/history?limit=10&cursor=99", t.Http.Requests[2].Url, "paging");
            await t.Api.Wallet.HistoryAsync();
            Check.Equal("https://game.test/api/v1/me/wallet/history", t.Http.Requests[3].Url, "no paging");
            Check.Throws<ArgumentNullException>(() => t.Api.Shop.PurchaseAsync(null, key), "no body");
        }

        static async Task Logout()
        {
            var t = new Setup();
            t.Http.Handle = r => FakeHttp.Json(204, "");
            await t.Api.Auth.LogoutAsync();
            Check.True(!t.Api.IsLoggedIn, "logged out");
            Check.Equal(null, t.Store.Load(), "forgotten");

            var u = new Setup();
            u.Http.Handle = r => r.Url.EndsWith("/auth/refresh") ? FakeHttp.Error(401, "AUTH_REFRESH_INVALID") : FakeHttp.Error(401, "AUTH_REQUIRED");
            await u.Api.Auth.LogoutAsync(); // the session is gone already: logged out here too, without an error
            Check.True(!u.Api.IsLoggedIn, "logged out anyway");
            Check.Equal(null, u.Store.Load(), "forgotten too");
        }

        static async Task LoginDuringRefresh()
        {
            var t = new Setup();
            var refreshAnswer = new TaskCompletionSource<HttpResponseData>();
            t.Http.Handle = r =>
            {
                if (r.Url.EndsWith("/auth/refresh")) return refreshAnswer.Task;
                if (r.Url.EndsWith("/auth/login")) return FakeHttp.Json(200, FakeHttp.Tokens("b1", "s1", 1800, 77));
                return Auth(r) == "Bearer a1" ? FakeHttp.Error(401, "AUTH_REQUIRED") : FakeHttp.Json(200, "{}");
            };
            Task call = t.Api.Me.MeAsync();
            await WaitFor(() => t.Http.Count("/auth/refresh") == 1, "the refresh");
            await t.Api.Auth.LoginAsync(new LoginRequest { Username = "other", Password = "secret-123", ClientVersion = "1" });
            refreshAnswer.SetResult(new HttpResponseData { Status = 200, Body = FakeHttp.Tokens("a2", "r2").Replace('\'', '"') });
            TanioApiException other = await Check.ThrowsAsync<TanioApiException>(() => call, "a call of 42 isn't sent as 77");
            Check.Equal(ErrorCodes.AUTH_REQUIRED, other.Code, "its code");
            Check.Equal(1, t.Http.Count("/api/v1/me"), "sent once, as 42 (its 401 began the refresh), not again as 77");
            Check.Equal(77L, t.Api.AccountId, "the new login stays");
            Check.Equal("s1", t.Store.Load().RefreshToken, "and is saved");
        }

        static async Task Versions()
        {
            Func<string, TanioApi> make = v => new TanioApi(new TanioOptions { BaseUrl = "https://game.test", ClientVersion = v }, new FakeHttp(), null);
            Check.Throws<ArgumentException>(() => make(null), "no version");
            Check.Throws<ArgumentException>(() => make(""), "empty");
            Check.Throws<ArgumentException>(() => make("1.2 beta"), "a space");
            Check.Throws<ArgumentException>(() => make(new string('1', 17)), "17 characters (the game's Hello takes 16)");
            Check.True(make("2.10.3-rc_1").Options.ClientVersion == "2.10.3-rc_1", "0-9 A-Z a-z . _ -");

            var t = new Setup(false);
            t.Http.Handle = r => r.Url.EndsWith("/auth/login") ? FakeHttp.Json(200, FakeHttp.Tokens("a1", "r1"))
                : FakeHttp.Json(200, "{'wsPath':'/ws/game/1','ticket':'t'}");
            await t.Api.Auth.LoginAsync(new LoginRequest { Username = "hero", Password = "secret-123" });
            Check.True(t.Http.Requests[0].Body.Contains("\"clientVersion\":\"1.2.3\""), "the version of the options: " + t.Http.Requests[0].Body);
            await t.Api.Auth.LoginAsync(new LoginRequest { Username = "hero", Password = "secret-123", ClientVersion = "9.9" });
            Check.True(t.Http.Requests[1].Body.Contains("\"clientVersion\":\"9.9\""), "a version of the game's own stays");
            await t.Api.Play.PlayAsync(new PlayRequest { Mode = "FFA" });
            Check.True(t.Http.Requests[2].Body.Contains("\"gameDataVersion\":7"), "the game data version of the options: " + t.Http.Requests[2].Body);

            // a transport whose own timeout throws TaskCanceledException (as HttpClient does): no answer, not a cancel
            var u = new Setup();
            u.Http.Handle = r => { throw new TaskCanceledException("the transport's timeout"); };
            TanioNetworkException lost = await Check.ThrowsAsync<TanioNetworkException>(() => u.Api.Me.MeAsync(), "a timeout");
            Check.True(lost.Message.Contains("(timeout)"), "why: " + lost.Message);
            using (var cancel = new CancellationTokenSource())
            {
                cancel.Cancel();
                await Check.ThrowsAsync<OperationCanceledException>(() => u.Api.Me.MeAsync(cancel.Token), "a cancel of the caller stays one");
            }
            Check.True(!JsonTime.TryParse(null, out DateTime none) && none == default(DateTime), "no time in null");
        }

        static HttpResponseData TokensAnswer(string access, string refresh, long expiresIn = 1800, long account = 42)
        {
            return new HttpResponseData { Status = 200, Body = FakeHttp.Tokens(access, refresh, expiresIn, account).Replace('\'', '"') };
        }

        static async Task DeleteAccount()
        {
            var t = new Setup();
            t.Http.Handle = r => FakeHttp.Error(403, ErrorCodes.AUTH_WRONG_PASSWORD);
            TanioApiException wrong = await Check.ThrowsAsync<TanioApiException>(
                () => t.Api.Auth.DeleteAccountAsync(new DeleteAccountRequest { Password = "wrong-123" }), "a wrong password");
            Check.Equal(ErrorCodes.AUTH_WRONG_PASSWORD, wrong.Code, "its code");
            Check.True(t.Api.IsLoggedIn, "still logged in");

            var u = new Setup();
            u.Now = Start.AddMinutes(31); // the token ended, and the session was ended on another device
            u.Http.Handle = r => r.Url.EndsWith("/auth/refresh") ? FakeHttp.Error(401, "AUTH_REFRESH_INVALID") : FakeHttp.Json(204, "");
            TanioApiException gone = await Check.ThrowsAsync<TanioApiException>(
                () => u.Api.Auth.DeleteAccountAsync(new DeleteAccountRequest { Password = "secret-123" }), "the session is gone");
            Check.Equal(ErrorCodes.AUTH_REFRESH_INVALID, gone.Code, "the player learns that nothing was deleted");
            Check.Equal(0, u.Http.Count("/account/delete"), "the delete was not sent");

            var v = new Setup();
            v.Http.Handle = r => FakeHttp.Json(204, "");
            await v.Api.Auth.DeleteAccountAsync(new DeleteAccountRequest { Password = "secret-123" });
            Check.True(!v.Api.IsLoggedIn, "deleted: logged out");
            Check.Equal(null, v.Store.Load(), "forgotten");
        }

        static async Task ETagCacheCleared()
        {
            var t = new Setup();
            t.Http.Handle = r =>
            {
                if (!r.Headers.ContainsKey("If-None-Match"))
                {
                    return FakeHttp.Json(200, "{'items':[{'id':7,'code':'SKIN_RED'}],'offers':[]}", "ETag", "\"v1\"");
                }
                t.Api.ForgetTokens(); // clears the cache while the GET is on its way
                return FakeHttp.Json(304, "");
            };
            CatalogInfo first = await t.Api.Shop.CatalogAsync();
            CatalogInfo second = await t.Api.Shop.CatalogAsync();
            Check.Equal(first.ToString(), second.ToString(), "the answer kept when the GET was sent");
        }

        static async Task RefreshNginxError()
        {
            var t = new Setup();
            t.Now = Start.AddMinutes(31);
            int refreshes = 0;
            t.Http.Handle = r =>
            {
                if (!r.Url.EndsWith("/auth/refresh")) return FakeHttp.Json(200, "{}");
                return ++refreshes == 1 ? FakeHttp.Json(502, "<html>502 Bad Gateway</html>") : Task.FromResult(TokensAnswer("a2", "r2"));
            };
            await t.Api.Me.MeAsync();
            Check.Equal(2, t.Http.Count("/auth/refresh"), "sent again");
            Check.True(t.Http.Requests.Where(r => r.Url.EndsWith("/auth/refresh")).All(r => r.Body.Contains("\"r1\"")), "with the same token");
            Check.Equal("r2", t.Store.Load().RefreshToken, "the new tokens are kept");

            var u = new Setup();
            u.Now = Start.AddMinutes(31);
            u.Http.Handle = r => r.Url.EndsWith("/auth/refresh") ? FakeHttp.Error(500, "INTERNAL_ERROR") : FakeHttp.Json(200, "{}");
            await u.Api.Me.MeAsync(); // the old token may still work
            Check.Equal(1, u.Http.Count("/auth/refresh"), "an error of the service itself is not sent again");
            Check.Equal("r1", u.Store.Load().RefreshToken, "still logged in");
        }

        static async Task CancelDuringRefresh()
        {
            var t = new Setup();
            t.Now = Start.AddMinutes(31);
            var refreshAnswer = new TaskCompletionSource<HttpResponseData>();
            t.Http.Handle = r => r.Url.EndsWith("/auth/refresh") ? refreshAnswer.Task : FakeHttp.Json(200, "{}");
            var cancel = new CancellationTokenSource();
            Task call = t.Api.Me.MeAsync(cancel.Token);
            await WaitFor(() => t.Http.Count("/auth/refresh") == 1, "the refresh");
            cancel.Cancel();
            await Check.ThrowsAsync<OperationCanceledException>(() => call, "the call stops waiting");
            refreshAnswer.SetResult(TokensAnswer("a2", "r2"));
            await WaitFor(() => t.Store.Load().RefreshToken == "r2", "the refresh kept anyway (rule 1)");
        }

        static async Task LogoutDuringRefresh()
        {
            var t = new Setup();
            t.Now = Start.AddMinutes(31);
            var refreshAnswer = new TaskCompletionSource<HttpResponseData>();
            t.Http.Handle = r => r.Url.EndsWith("/auth/refresh") ? refreshAnswer.Task : FakeHttp.Json(200, "{}");
            Task call = t.Api.Me.MeAsync();
            await WaitFor(() => t.Http.Count("/auth/refresh") == 1, "the refresh");
            t.Api.ForgetTokens();
            refreshAnswer.SetResult(TokensAnswer("a2", "r2"));
            TanioApiException e = await Check.ThrowsAsync<TanioApiException>(() => call, "the waiting call");
            Check.Equal(ErrorCodes.AUTH_REQUIRED, e.Code, "nobody is logged in");
            Check.Equal(0, t.Http.Count("/api/v1/me"), "the call was not sent");
            Check.True(!t.Api.IsLoggedIn, "still logged out");
            Check.Equal(null, t.Store.Load(), "nothing saved");
        }

        static async Task NewLoginOwnRefresh()
        {
            var t = new Setup();
            t.Now = Start.AddMinutes(31);
            var oldRefresh = new TaskCompletionSource<HttpResponseData>();
            t.Http.Handle = r =>
            {
                if (r.Url.EndsWith("/auth/login")) return FakeHttp.Json(200, FakeHttp.Tokens("b1", "s1", 60, 77)); // ends within 2 min
                if (r.Url.EndsWith("/auth/refresh")) return r.Body.Contains("\"r1\"") ? oldRefresh.Task : Task.FromResult(TokensAnswer("b2", "s2", 1800, 77));
                return FakeHttp.Json(200, "{}");
            };
            Task oldCall = t.Api.Me.MeAsync();
            await WaitFor(() => t.Http.Count("/auth/refresh") == 1, "the refresh of the old session");
            await t.Api.Auth.LoginAsync(new LoginRequest { Username = "other", Password = "secret-123", ClientVersion = "1" });
            await t.Api.Me.MeAsync(); // needs its own refresh
            Check.Equal("Bearer b2", t.Http.Requests.Last().Headers["Authorization"], "with the token of its own refresh");
            oldRefresh.SetResult(new HttpResponseData { Status = 401, Body = "{\"error\":{\"code\":\"AUTH_REFRESH_INVALID\"}}" });
            await Check.ThrowsAsync<TanioApiException>(() => oldCall, "the call of the old session");
            Check.True(t.Api.IsLoggedIn, "the new session stays");
            Check.Equal("s2", t.Store.Load().RefreshToken, "with its tokens");
        }

        /// <summary>A main thread for the tests: the posts wait until Run.</summary>
        sealed class QueueContext : SynchronizationContext
        {
            readonly List<KeyValuePair<SendOrPostCallback, object>> posts = new List<KeyValuePair<SendOrPostCallback, object>>();

            public override void Post(SendOrPostCallback d, object state)
            {
                lock (posts) posts.Add(new KeyValuePair<SendOrPostCallback, object>(d, state));
            }

            public int Run(bool reversed)
            {
                List<KeyValuePair<SendOrPostCallback, object>> now;
                lock (posts)
                {
                    now = new List<KeyValuePair<SendOrPostCallback, object>>(posts);
                    posts.Clear();
                }
                if (reversed) now.Reverse();
                foreach (KeyValuePair<SendOrPostCallback, object> post in now) post.Key(post.Value);
                return now.Count;
            }
        }

        static async Task MainThreadStore()
        {
            var main = new QueueContext();
            SynchronizationContext before = SynchronizationContext.Current;
            SynchronizationContext.SetSynchronizationContext(main);
            Setup t;
            try
            {
                t = new Setup(false); // made on the main thread
            }
            finally
            {
                SynchronizationContext.SetSynchronizationContext(before);
            }
            t.Http.Handle = r => FakeHttp.Json(200, FakeHttp.Tokens("a1", "r1"));
            int changed = 0;
            t.Api.TokensChanged += () => changed++;
            await t.Api.Auth.LoginAsync(new LoginRequest { Username = "hero", Password = "secret-123", ClientVersion = "1" });
            Check.Equal(null, t.Store.Load(), "not saved off the main thread");
            Check.Equal(0, changed, "no event off the main thread");
            t.Api.ForgetTokens();
            Check.True(main.Run(true) >= 3, "the posts ran on the main thread, the last one first");
            Check.Equal(null, t.Store.Load(), "the store has the tokens of now: none");
            Check.Equal(1, changed, "TokensChanged on the main thread");
            await t.Api.Auth.LoginAsync(new LoginRequest { Username = "hero", Password = "secret-123", ClientVersion = "1" });
            main.Run(false);
            Check.Equal("r1", t.Store.Load().RefreshToken, "saved");
        }

        static async Task WaitFor(Func<bool> condition, string what)
        {
            for (int i = 0; i < 200; i++)
            {
                if (condition()) return;
                await Task.Delay(10);
            }
            throw new Exception("waited in vain for " + what);
        }
    }
}
