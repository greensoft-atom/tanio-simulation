using System;
using System.Collections.Generic;
using System.Globalization;
using System.Runtime.CompilerServices;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using Tanio.Client.Json;
using Tanio.Client.Net;

[assembly: InternalsVisibleTo("Tanio.Client.Tests")]

namespace Tanio.Client.Api
{
    /// <summary>
    /// The REST client (docs/backend/csharp-client.md §4): every call of the four services, grouped by their Java controllers
    /// (<c>api.Shop.PurchaseAsync(...)</c>; the groups are in Api/Generated). It keeps the tokens, refreshes them by the rules of
    /// http-api.md and turns refusals into <see cref="TanioApiException"/>. Make it on the main thread: the token store and the
    /// events are called there.
    /// </summary>
    public sealed partial class TanioApi
    {
        const string RefreshPath = "/api/v1/auth/refresh";
        const int MaxCached = 32;

        readonly IHttpTransport transport;
        readonly ITokenStore store;
        readonly SynchronizationContext main;
        readonly object gate = new object();
        readonly object storeGate = new object();
        readonly Dictionary<string, HttpResponseData> cache = new Dictionary<string, HttpResponseData>();

        TokenSet tokens;
        TaskCompletionSource<TokenSet> refreshing;
        string refreshingFrom;

        public TanioApi(TanioOptions options, IHttpTransport transport, ITokenStore store)
        {
            if (options == null) throw new ArgumentNullException("options");
            if (transport == null) throw new ArgumentNullException("transport");
            if (!ValidVersion(options.ClientVersion))
            {
                // one version for login, refresh, the lobby URL and the game's Hello (16 bytes at most there)
                throw new ArgumentException("TanioOptions.ClientVersion is needed: 1 to 16 of 0-9 A-Z a-z . _ - (Application.version)");
            }
            Options = options;
            this.transport = transport;
            this.store = store ?? new MemoryTokenStore();
            main = SynchronizationContext.Current;
            tokens = this.store.Load();
            Clock = () => DateTime.UtcNow;
            RefreshRetryDelays = new[] { TimeSpan.FromSeconds(1), TimeSpan.FromSeconds(3) };
        }

        public TanioOptions Options { get; private set; }

        /// <summary>The refresh token is no longer valid (or the account was banned or deleted): show the login.</summary>
        public event Action LoggedOut;

        /// <summary>Login or refresh answered CLIENT_TOO_OLD: the app must be updated first.</summary>
        public event Action<TanioApiException> UpdateNeeded;

        /// <summary>Login or refresh answered MAINTENANCE: show the news, ask GET /config again later.</summary>
        public event Action<TanioApiException> Maintenance;

        /// <summary>New tokens after a login or a refresh. The lobby socket sends "auth" with the new access token.</summary>
        public event Action TokensChanged;

        /// <summary>The time; tests set it.</summary>
        internal Func<DateTime> Clock { get; set; }

        /// <summary>The waits between the tries of one refresh without an answer (all within the 60 s of rule 4).</summary>
        internal TimeSpan[] RefreshRetryDelays { get; set; }

        public bool IsLoggedIn
        {
            get { lock (gate) return tokens != null; }
        }

        /// <summary>The account of the logged-in player, or 0.</summary>
        public long AccountId
        {
            get { lock (gate) return tokens == null ? 0 : tokens.AccountId; }
        }

        /// <summary>The current access token, or null.</summary>
        public string AccessToken
        {
            get { lock (gate) return tokens == null ? null : tokens.AccessToken; }
        }

        /// <summary>Forgets the tokens here (the server's session stays; <c>Auth.LogoutAsync</c> ends it too).</summary>
        public void ForgetTokens()
        {
            lock (gate) tokens = null;
            ClearCache();
            OnMain(SyncStore);
        }

        /// <summary>The lobby closed with 4403 (banned or deleted): the tokens of that account are gone, and LoggedOut is raised.</summary>
        internal void AccountClosed(long accountId)
        {
            lock (gate)
            {
                if (tokens == null || tokens.AccountId != accountId) return; // another login came meanwhile
                tokens = null;
            }
            ClearCache();
            OnMain(SyncStore);
            OnMain(() => Raise(LoggedOut));
        }

        static bool ValidVersion(string version)
        {
            if (string.IsNullOrEmpty(version) || version.Length > 16) return false;
            foreach (char ch in version)
            {
                bool ok = (ch >= '0' && ch <= '9') || (ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z') || ch == '.' || ch == '_' || ch == '-';
                if (!ok) return false;
            }
            return true;
        }

        /// <summary>
        /// An access token that is valid for at least <see cref="TanioOptions.RefreshBefore"/>: refreshes first if needed. For
        /// the lobby socket before it connects. Null if nobody is logged in.
        /// </summary>
        public async Task<string> FreshAccessTokenAsync(CancellationToken cancel = default(CancellationToken))
        {
            TokenSet now;
            lock (gate) now = tokens == null ? null : tokens.Copy();
            if (now == null) return null;
            if (now.AccessExpiresAt - Clock() > Options.RefreshBefore) return now.AccessToken;
            TokenSet fresh = await RefreshFromAsync(now.AccessToken, cancel).ConfigureAwait(false);
            return fresh.AccessToken;
        }

        /// <summary>
        /// Refreshes now, unless another refresh already replaced <paramref name="usedAccessToken"/> (then its tokens are used).
        /// For the lobby socket after a close with 4401.
        /// </summary>
        public async Task<string> RefreshAsync(string usedAccessToken, CancellationToken cancel = default(CancellationToken))
        {
            TokenSet fresh = await RefreshFromAsync(usedAccessToken, cancel).ConfigureAwait(false);
            return fresh.AccessToken;
        }

        // ---- used by the generated calls ----

        internal async Task<T> SendAsync<T>(ApiRequest request, Func<JsonReader, T> read, CancellationToken cancel)
        {
            HttpResponseData answer = await ExchangeAsync(request, cancel).ConfigureAwait(false);
            return Read(answer, read);
        }

        internal async Task SendAsync(ApiRequest request, CancellationToken cancel)
        {
            await ExchangeAsync(request, cancel).ConfigureAwait(false);
        }

        /// <summary>Login: the answer's tokens are kept and saved at once.</summary>
        internal async Task<LoginTokens> SendLoginAsync(ApiRequest request, CancellationToken cancel)
        {
            HttpResponseData answer;
            try
            {
                answer = await ExchangeAsync(request, cancel).ConfigureAwait(false);
            }
            catch (TanioApiException e)
            {
                Announce(e);
                throw;
            }
            LoginTokens login = Read(answer, LoginTokens.Read);
            Keep(login, null);
            return login;
        }

        /// <summary>Logout: the tokens are forgotten, also if the server says the session is gone (401).</summary>
        internal async Task SendLogoutAsync(ApiRequest request, CancellationToken cancel)
        {
            try
            {
                await ExchangeAsync(request, cancel).ConfigureAwait(false);
            }
            catch (TanioApiException e)
            {
                if (e.HttpStatus != 401) throw;
            }
            ForgetTokens();
        }

        /// <summary>Deleting the account: the tokens are forgotten only after the server deleted it; any refusal is thrown.</summary>
        internal async Task SendDeleteAccountAsync(ApiRequest request, CancellationToken cancel)
        {
            await ExchangeAsync(request, cancel).ConfigureAwait(false);
            ForgetTokens();
        }

        // ---- the exchange ----

        async Task<HttpResponseData> ExchangeAsync(ApiRequest request, CancellationToken cancel)
        {
            TokenSet used = request.Auth ? await TokenForCallAsync(cancel).ConfigureAwait(false) : null;
            string token = used == null ? null : used.AccessToken;
            // The kept answer of a GET is taken now: a 304 means this one, also if the cache is cleared meanwhile
            string key = request.Method == "GET" ? request.PathAndQuery : null;
            HttpResponseData kept = null;
            if (key != null)
            {
                lock (gate) cache.TryGetValue(key, out kept);
            }
            string etag = kept == null ? null : kept.Header("ETag");
            HttpResponseData answer = await RawAsync(request, token, etag, cancel).ConfigureAwait(false);
            if (request.Auth && answer.Status == 401 && CodeOf(answer) == ErrorCodes.AUTH_REQUIRED)
            {
                TokenSet fresh = await RefreshFromAsync(token, cancel).ConfigureAwait(false);
                if (fresh.AccountId != used.AccountId) throw AccountChanged(); // never again with another player's token
                answer = await RawAsync(request, fresh.AccessToken, etag, cancel).ConfigureAwait(false);
            }
            if (answer.Status == 304 && kept != null) return kept;
            if (answer.Status < 200 || answer.Status > 299)
            {
                throw TanioApiException.FromAnswer(answer.Status, answer.Body, answer.Header("X-Request-Id"));
            }
            if (key != null && answer.Header("ETag") != null)
            {
                lock (gate)
                {
                    if (cache.Count >= MaxCached && !cache.ContainsKey(key)) cache.Clear();
                    cache[key] = answer;
                }
            }
            return answer;
        }

        /// <summary>The tokens for a call: of the account logged in when the call began.</summary>
        async Task<TokenSet> TokenForCallAsync(CancellationToken cancel)
        {
            TokenSet now;
            lock (gate) now = tokens == null ? null : tokens.Copy();
            if (now == null) throw new TanioApiException(401, ErrorCodes.AUTH_REQUIRED, "nobody is logged in", null, null);
            if (now.AccessExpiresAt - Clock() > Options.RefreshBefore) return now;
            TokenSet fresh;
            try
            {
                fresh = await RefreshFromAsync(now.AccessToken, cancel).ConfigureAwait(false);
            }
            catch (TanioNetworkException)
            {
                return now; // the old one may still work; a 401 refreshes again
            }
            catch (TanioApiException e)
            {
                if (e.Code == ErrorCodes.AUTH_REFRESH_INVALID || e.Code == ErrorCodes.AUTH_REQUIRED || e.Code == ErrorCodes.CLIENT_TOO_OLD
                    || e.Code == ErrorCodes.MAINTENANCE)
                {
                    throw;
                }
                return now;
            }
            if (fresh.AccountId != now.AccountId) throw AccountChanged();
            return fresh;
        }

        static TanioApiException AccountChanged()
        {
            return new TanioApiException(401, ErrorCodes.AUTH_REQUIRED, "another account logged in during the call", null, null);
        }

        async Task<HttpResponseData> RawAsync(ApiRequest request, string token, string etag, CancellationToken cancel)
        {
            var http = new HttpRequestData
            {
                Method = request.Method,
                Url = Options.BaseUrl.TrimEnd('/') + request.PathAndQuery,
                Body = request.Body,
                TimeoutSeconds = Options.TimeoutSeconds,
            };
            http.Headers["Accept"] = "application/json";
            if (request.Body != null) http.Headers["Content-Type"] = "application/json; charset=utf-8";
            if (token != null) http.Headers["Authorization"] = "Bearer " + token;
            if (request.IdempotencyKey != null) http.Headers["Idempotency-Key"] = request.IdempotencyKey;
            if (etag != null) http.Headers["If-None-Match"] = etag;
            try
            {
                HttpResponseData answer = await transport.SendAsync(http, cancel).ConfigureAwait(false);
                if (answer == null) throw new TanioNetworkException("no answer");
                return answer;
            }
            catch (TanioNetworkException)
            {
                throw;
            }
            catch (OperationCanceledException e)
            {
                if (cancel.IsCancellationRequested) throw;
                // not cancelled by the caller: a transport's own timeout (HttpClient throws TaskCanceledException)
                throw new TanioNetworkException("no answer from " + Shown(http.Url) + " (timeout)", e);
            }
            catch (Exception e)
            {
                throw new TanioNetworkException("no answer from " + Shown(http.Url) + ": " + e.Message, e);
            }
        }

        // ---- refresh (http-api.md "Rules for the client: refresh token") ----

        /// <summary>
        /// Rule 2: one refresh at a time; who comes while one runs for the same tokens waits for it. A cancelled caller stops
        /// waiting, the refresh goes on (its answer must be kept, rule 1).
        /// </summary>
        Task<TokenSet> RefreshFromAsync(string usedAccessToken, CancellationToken cancel)
        {
            TaskCompletionSource<TokenSet> mine;
            string refreshToken;
            lock (gate)
            {
                if (tokens == null) return FromError(NobodyLoggedIn());
                if (usedAccessToken != null && tokens.AccessToken != usedAccessToken) return FromResult(tokens.Copy());
                if (refreshing != null && refreshingFrom == tokens.RefreshToken) return WaitAsync(refreshing.Task, cancel);
                mine = refreshing = new TaskCompletionSource<TokenSet>(TaskCreationOptions.RunContinuationsAsynchronously);
                refreshToken = refreshingFrom = tokens.RefreshToken;
            }
            RunRefresh(mine, refreshToken);
            return WaitAsync(mine.Task, cancel);
        }

        static async Task<TokenSet> WaitAsync(Task<TokenSet> task, CancellationToken cancel)
        {
            if (!cancel.CanBeCanceled || task.IsCompleted) return await task.ConfigureAwait(false);
            var cancelled = new TaskCompletionSource<bool>(TaskCreationOptions.RunContinuationsAsynchronously);
            using (cancel.Register(() => cancelled.TrySetResult(true)))
            {
                if (await Task.WhenAny(task, cancelled.Task).ConfigureAwait(false) != task) throw new OperationCanceledException(cancel);
            }
            return await task.ConfigureAwait(false);
        }

        static TanioApiException NobodyLoggedIn()
        {
            return new TanioApiException(401, ErrorCodes.AUTH_REQUIRED, "nobody is logged in", null, null);
        }

        async void RunRefresh(TaskCompletionSource<TokenSet> flight, string refreshToken)
        {
            try
            {
                flight.SetResult(await RefreshWithRetriesAsync(refreshToken).ConfigureAwait(false));
            }
            catch (Exception e)
            {
                flight.SetException(e);
            }
            finally
            {
                lock (gate)
                {
                    if (refreshing == flight)
                    {
                        refreshing = null;
                        refreshingFrom = null;
                    }
                }
            }
        }

        async Task<TokenSet> RefreshWithRetriesAsync(string refreshToken)
        {
            var request = new ApiRequest("POST", RefreshPath, false);
            request.Json(w => w.BeginObject().Name("refreshToken").String(refreshToken).Name("clientVersion").String(Options.ClientVersion)
                .EndObject());
            for (int attempt = 0; ; attempt++)
            {
                HttpResponseData answer;
                try
                {
                    answer = await RawAsync(request, null, null, CancellationToken.None).ConfigureAwait(false);
                }
                catch (TanioNetworkException)
                {
                    // Rule 4: no answer, so the same refresh token again (the server takes the one before for 60 s)
                    if (attempt >= RefreshRetryDelays.Length) throw;
                    await Task.Delay(RefreshRetryDelays[attempt]).ConfigureAwait(false);
                    continue;
                }
                if (answer.Status >= 200 && answer.Status <= 299)
                {
                    return Keep(Read(answer, LoginTokens.Read), refreshToken);
                }
                TanioApiException refused = TanioApiException.FromAnswer(answer.Status, answer.Body, answer.Header("X-Request-Id"));
                bool notOurs = refused.Code == ErrorCodes.Http(answer.Status);
                if (answer.Status >= 500 && notOurs && attempt < RefreshRetryDelays.Length)
                {
                    // Rule 4 too: nginx answered (502, 504), not the service, which may have rotated the token already
                    await Task.Delay(RefreshRetryDelays[attempt]).ConfigureAwait(false);
                    continue;
                }
                if (refused.Code == ErrorCodes.AUTH_REFRESH_INVALID)
                {
                    bool same;
                    lock (gate)
                    {
                        same = tokens != null && tokens.RefreshToken == refreshToken;
                        if (same) tokens = null;
                    }
                    if (same)
                    {
                        ClearCache();
                        OnMain(SyncStore);
                        OnMain(() => Raise(LoggedOut));
                    }
                }
                else
                {
                    Announce(refused); // rule 5: any other error keeps the player logged in
                }
                throw refused;
            }
        }

        /// <summary>Keeps new tokens (rule 1: saved at once), unless the player logged in again during a refresh.</summary>
        TokenSet Keep(LoginTokens login, string usedRefreshToken)
        {
            if (login == null || login.AccessToken == null || login.RefreshToken == null)
            {
                throw new TanioApiException(200, ErrorCodes.BAD_ANSWER, "the answer has no tokens", null, null);
            }
            var fresh = new TokenSet
            {
                AccessToken = login.AccessToken,
                RefreshToken = login.RefreshToken,
                AccessExpiresAt = Clock().AddSeconds(login.ExpiresIn),
                AccountId = login.AccountId ?? 0,
            };
            bool changedAccount;
            lock (gate)
            {
                if (usedRefreshToken != null && tokens == null) throw NobodyLoggedIn(); // a logout came in between
                if (usedRefreshToken != null && tokens.RefreshToken != usedRefreshToken) return tokens.Copy(); // a login came in between
                changedAccount = tokens == null || tokens.AccountId != fresh.AccountId;
                tokens = fresh;
            }
            if (changedAccount) ClearCache();
            OnMain(SyncStore);
            OnMain(() => Raise(TokensChanged));
            return fresh.Copy();
        }

        void Announce(TanioApiException e)
        {
            if (e.Code == ErrorCodes.CLIENT_TOO_OLD) OnMain(() => Raise(UpdateNeeded, e));
            else if (e.Code == ErrorCodes.MAINTENANCE) OnMain(() => Raise(Maintenance, e));
        }

        // ---- small parts ----

        static T Read<T>(HttpResponseData answer, Func<JsonReader, T> read)
        {
            if (read == null || string.IsNullOrEmpty(answer.Body)) return default(T);
            try
            {
                return JsonReader.Parse(answer.Body, read);
            }
            catch (JsonException e)
            {
                throw new TanioApiException(answer.Status, ErrorCodes.BAD_ANSWER, e.Message, answer.Header("X-Request-Id"), null);
            }
        }

        /// <summary>A URL for an error text: without its query.</summary>
        static string Shown(string url)
        {
            int q = url.IndexOf('?');
            return q < 0 ? url : url.Substring(0, q) + "?…";
        }

        static string CodeOf(HttpResponseData answer)
        {
            return TanioApiException.FromAnswer(answer.Status, answer.Body, null).Code;
        }

        void ClearCache()
        {
            lock (gate) cache.Clear();
        }

        /// <summary>
        /// Writes the tokens of now into the store (or clears it). Each change of the tokens posts this, and each run writes the
        /// state of its own time, so the store ends with the last tokens, whatever the order of the posts.
        /// </summary>
        void SyncStore()
        {
            lock (storeGate)
            {
                TokenSet now;
                lock (gate) now = tokens == null ? null : tokens.Copy();
                if (now == null) store.Clear();
                else store.Save(now);
            }
        }

        /// <summary>Runs on the main thread: at once if this is it (or there is none, as in tests), else at its next turn.</summary>
        void OnMain(Action action)
        {
            if (main == null || SynchronizationContext.Current == main) Safe(action);
            else main.Post(_ => Safe(action), null);
        }

        static void Safe(Action action)
        {
            try
            {
                action();
            }
            catch (Exception e)
            {
                TanioLog.Warn("a handler of the game failed: " + e);
            }
        }

        static void Raise(Action handler)
        {
            if (handler != null) handler();
        }

        static void Raise<T>(Action<T> handler, T value)
        {
            if (handler != null) handler(value);
        }

        static Task<TokenSet> FromResult(TokenSet value)
        {
            var done = new TaskCompletionSource<TokenSet>();
            done.SetResult(value);
            return done.Task;
        }

        static Task<TokenSet> FromError(Exception e)
        {
            var done = new TaskCompletionSource<TokenSet>();
            done.SetException(e);
            return done.Task;
        }
    }

    /// <summary>A request as the generated calls build it.</summary>
    public sealed class ApiRequest
    {
        readonly StringBuilder query = new StringBuilder();

        public ApiRequest(string method, string path, bool auth)
        {
            Method = method;
            Path = path;
            Auth = auth;
        }

        public string Method { get; private set; }

        public string Path { get; private set; }

        /// <summary>With the access token (every call that the OpenAPI doesn't mark public).</summary>
        public bool Auth { get; private set; }

        public string Body { get; private set; }

        public string IdempotencyKey { get; set; }

        public string PathAndQuery
        {
            get { return Path + query; }
        }

        public ApiRequest Query(string name, string value)
        {
            if (value == null) return this;
            query.Append(query.Length == 0 ? '?' : '&').Append(Uri.EscapeDataString(name)).Append('=').Append(Uri.EscapeDataString(value));
            return this;
        }

        public ApiRequest Query(string name, long? value)
        {
            return Query(name, value == null ? null : value.Value.ToString(CultureInfo.InvariantCulture));
        }

        public ApiRequest Query(string name, bool? value)
        {
            return Query(name, value == null ? null : value.Value ? "true" : "false");
        }

        public ApiRequest Json(Action<JsonWriter> write)
        {
            var writer = new JsonWriter();
            write(writer);
            Body = writer.ToString();
            return this;
        }

        /// <summary>A part of a path: {id} and the like.</summary>
        public static string Part(string value)
        {
            if (string.IsNullOrEmpty(value)) throw new ArgumentException("a path part is empty");
            return Uri.EscapeDataString(value);
        }

        public static string Part(long value)
        {
            return value.ToString(CultureInfo.InvariantCulture);
        }
    }

    /// <summary>
    /// Where the library writes what goes wrong outside of a call (Unity: set it to Debug.LogWarning). Called on any thread,
    /// also on the sockets' own: no UI in it.
    /// </summary>
    public static class TanioLog
    {
        public static Action<string> Warn = message => { };
    }
}
