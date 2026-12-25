// Made by client/tools/gen_api.py from client/api/identity.json. Don't change it here: change the Java code, write the OpenAPI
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
        /// <summary>The calls of AuthController in identity-service.</summary>
        public AuthCalls Auth { get { return auth ?? (auth = new AuthCalls(this)); } }
        AuthCalls auth;

        /// <summary>The calls of ConfigController in identity-service.</summary>
        public ConfigCalls Config { get { return config ?? (config = new ConfigCalls(this)); } }
        ConfigCalls config;
    }

    /// <summary>The calls of AuthController in identity-service: api.Auth.</summary>
    public sealed class AuthCalls
    {
        readonly TanioApi api;

        internal AuthCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>Change the own password. All other devices are logged out</summary>
        /// <remarks>POST /api/v1/auth/password</remarks>
        public Task ChangePasswordAsync(ChangePasswordRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/auth/password", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, cancel);
        }

        /// <summary>Delete my account, at once and for ever. Gems, items and the name are lost</summary>
        /// <remarks>POST /api/v1/auth/account/delete</remarks>
        public Task DeleteAccountAsync(DeleteAccountRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/auth/account/delete", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendDeleteAccountAsync(request, cancel);
        }

        /// <summary>Log out one of my devices, for example a lost phone</summary>
        /// <remarks>DELETE /api/v1/auth/sessions/{sessionId}</remarks>
        public Task EndSessionAsync(long sessionId, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("DELETE", "/api/v1/auth/sessions/" + ApiRequest.Part(sessionId), true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>Log in. Send the access token with every other request: Authorization: Bearer &lt;accessToken&gt;</summary>
        /// <remarks>POST /api/v1/auth/login (no token)</remarks>
        public Task<LoginTokens> LoginAsync(LoginRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/auth/login", false);
            if (body == null) throw new ArgumentNullException("body");
            if (body.ClientVersion == null) body.ClientVersion = api.Options.ClientVersion;
            request.Json(w => body.Write(w));
            return api.SendLoginAsync(request, cancel);
        }

        /// <summary>My logins of the last 90 days, newest first, also the ones with a wrong password</summary>
        /// <remarks>GET /api/v1/auth/login-history</remarks>
        public Task<PageResponseAccountDetailsLogin> LoginHistoryAsync(int? limit = null, long? cursor = null, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/auth/login-history", true);
            request.Query("limit", limit);
            request.Query("cursor", cursor);
            return api.SendAsync(request, r => PageResponseAccountDetailsLogin.Read(r), cancel);
        }

        /// <summary>Log out on this device. Then forget both tokens</summary>
        /// <remarks>POST /api/v1/auth/logout</remarks>
        public Task LogoutAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/auth/logout", true);
            return api.SendLogoutAsync(request, cancel);
        }

        /// <summary>Create an account. Then log in with the same username and password.</summary>
        /// <remarks>POST /api/v1/auth/register (no token)</remarks>
        public Task<RegisterResponse> RegisterAsync(RegisterRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/auth/register", false);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, r => RegisterResponse.Read(r), cancel);
        }

        /// <summary>The devices where I'm logged in. currentSessionId is this device</summary>
        /// <remarks>GET /api/v1/auth/sessions</remarks>
        public Task<MyDevices> SessionsAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/auth/sessions", true);
            return api.SendAsync(request, r => MyDevices.Read(r), cancel);
        }
    }

    /// <summary>The calls of ConfigController in identity-service: api.Config.</summary>
    public sealed class ConfigCalls
    {
        readonly TanioApi api;

        internal ConfigCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>Ask this first, before the login: lowest client version, maintenance, version of the game rules</summary>
        /// <remarks>GET /api/v1/config (no token)</remarks>
        public Task<ClientConfig> ConfigAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/config", false);
            return api.SendAsync(request, r => ClientConfig.Read(r), cancel);
        }
    }

    /// <summary>A JSON object of identity-service.</summary>
    public sealed partial class AccountDetailsLogin : IJsonObject
    {
        public DateTime? At { get; set; }
        public string ClientVersion { get; set; }
        public string Ip { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see ResultRaw.</summary>
        public LoginResult Result { get; set; }
        /// <summary>The text of Result as the server sent it.</summary>
        public string ResultRaw { get; set; }

        /// <summary>Reads one AccountDetailsLogin, or null.</summary>
        public static AccountDetailsLogin Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new AccountDetailsLogin();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "at": o.At = r.ReadNullableDateTime(); break;
                    case "clientVersion": o.ClientVersion = r.ReadString(); break;
                    case "ip": o.Ip = r.ReadString(); break;
                    case "result": o.ResultRaw = r.ReadString(); o.Result = EnumText.ParseLoginResult(o.ResultRaw); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (At.HasValue) w.Name("at").DateTime(At.Value);
            if (ClientVersion != null) { w.Name("clientVersion"); w.String(ClientVersion); }
            if (Ip != null) { w.Name("ip"); w.String(Ip); }
            if (Result != 0 || ResultRaw != null) w.Name("result").String(Result != 0 ? EnumText.Text(Result) : ResultRaw);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of identity-service.</summary>
    public sealed partial class AccountDetailsSession : IJsonObject
    {
        public string ClientVersion { get; set; }
        public DateTime? CreatedAt { get; set; }
        public string Device { get; set; }
        public long? Id { get; set; }
        public string Ip { get; set; }
        public DateTime? LastUsedAt { get; set; }

        /// <summary>Reads one AccountDetailsSession, or null.</summary>
        public static AccountDetailsSession Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new AccountDetailsSession();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "clientVersion": o.ClientVersion = r.ReadString(); break;
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "device": o.Device = r.ReadString(); break;
                    case "id": o.Id = r.ReadNullableLong(); break;
                    case "ip": o.Ip = r.ReadString(); break;
                    case "lastUsedAt": o.LastUsedAt = r.ReadNullableDateTime(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (ClientVersion != null) { w.Name("clientVersion"); w.String(ClientVersion); }
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            if (Device != null) { w.Name("device"); w.String(Device); }
            if (Id.HasValue) w.Name("id").Long(Id.Value);
            if (Ip != null) { w.Name("ip"); w.String(Ip); }
            if (LastUsedAt.HasValue) w.Name("lastUsedAt").DateTime(LastUsedAt.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of identity-service.</summary>
    public sealed partial class ChangePasswordRequest : IJsonObject
    {
        /// <summary>(length 8 to 64; example "new-secret-123")</summary>
        public string NewPassword { get; set; }
        /// <summary>(length 0 to 64; example "secret-123")</summary>
        public string OldPassword { get; set; }

        /// <summary>Reads one ChangePasswordRequest, or null.</summary>
        public static ChangePasswordRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ChangePasswordRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "newPassword": o.NewPassword = r.ReadString(); break;
                    case "oldPassword": o.OldPassword = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (NewPassword != null) { w.Name("newPassword"); w.String(NewPassword); }
            if (OldPassword != null) { w.Name("oldPassword"); w.String(OldPassword); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of identity-service.</summary>
    public sealed partial class ClientConfig : IJsonObject
    {
        public int GameDataVersion { get; set; }
        public bool Maintenance { get; set; }
        public string MinClientVersion { get; set; }
        public DateTime? ServerTime { get; set; }

        /// <summary>Reads one ClientConfig, or null.</summary>
        public static ClientConfig Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ClientConfig();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "gameDataVersion": o.GameDataVersion = r.ReadInt(); break;
                    case "maintenance": o.Maintenance = r.ReadBool(); break;
                    case "minClientVersion": o.MinClientVersion = r.ReadString(); break;
                    case "serverTime": o.ServerTime = r.ReadNullableDateTime(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("gameDataVersion").Long(GameDataVersion);
            w.Name("maintenance").Bool(Maintenance);
            if (MinClientVersion != null) { w.Name("minClientVersion"); w.String(MinClientVersion); }
            if (ServerTime.HasValue) w.Name("serverTime").DateTime(ServerTime.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of identity-service.</summary>
    public sealed partial class DeleteAccountRequest : IJsonObject
    {
        /// <summary>The password again, so a phone that somebody else picks up isn't enough (length 0 to 64; example "secret-123")</summary>
        public string Password { get; set; }

        /// <summary>Reads one DeleteAccountRequest, or null.</summary>
        public static DeleteAccountRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new DeleteAccountRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "password": o.Password = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Password != null) { w.Name("password"); w.String(Password); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of identity-service.</summary>
    public sealed partial class LoginRequest : IJsonObject
    {
        /// <summary>(pattern [0-9A-Za-z._-]{1,20}; example "1.0.0")</summary>
        public string ClientVersion { get; set; }
        /// <summary>(length 0 to 100; example "Pixel 8")</summary>
        public string DeviceInfo { get; set; }
        /// <summary>(length 0 to 64; example "secret-123")</summary>
        public string Password { get; set; }
        /// <summary>(length 0 to 64; example "tank_hero")</summary>
        public string Username { get; set; }

        /// <summary>Reads one LoginRequest, or null.</summary>
        public static LoginRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new LoginRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "clientVersion": o.ClientVersion = r.ReadString(); break;
                    case "deviceInfo": o.DeviceInfo = r.ReadString(); break;
                    case "password": o.Password = r.ReadString(); break;
                    case "username": o.Username = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (ClientVersion != null) { w.Name("clientVersion"); w.String(ClientVersion); }
            if (DeviceInfo != null) { w.Name("deviceInfo"); w.String(DeviceInfo); }
            if (Password != null) { w.Name("password"); w.String(Password); }
            if (Username != null) { w.Name("username"); w.String(Username); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of identity-service.</summary>
    public sealed partial class LoginTokens : IJsonObject
    {
        public string AccessToken { get; set; }
        public long? AccountId { get; set; }
        public long ExpiresIn { get; set; }
        public string RefreshToken { get; set; }

        /// <summary>Reads one LoginTokens, or null.</summary>
        public static LoginTokens Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new LoginTokens();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accessToken": o.AccessToken = r.ReadString(); break;
                    case "accountId": o.AccountId = r.ReadNullableLong(); break;
                    case "expiresIn": o.ExpiresIn = r.ReadLong(); break;
                    case "refreshToken": o.RefreshToken = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (AccessToken != null) { w.Name("accessToken"); w.String(AccessToken); }
            if (AccountId.HasValue) w.Name("accountId").Long(AccountId.Value);
            w.Name("expiresIn").Long(ExpiresIn);
            if (RefreshToken != null) { w.Name("refreshToken"); w.String(RefreshToken); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of identity-service.</summary>
    public sealed partial class MyDevices : IJsonObject
    {
        public long? CurrentSessionId { get; set; }
        public List<AccountDetailsSession> Sessions { get; set; }

        /// <summary>Reads one MyDevices, or null.</summary>
        public static MyDevices Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new MyDevices();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "currentSessionId": o.CurrentSessionId = r.ReadNullableLong(); break;
                    case "sessions": o.Sessions = r.ReadList(rr => AccountDetailsSession.Read(rr)); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (CurrentSessionId.HasValue) w.Name("currentSessionId").Long(CurrentSessionId.Value);
            if (Sessions != null) { w.Name("sessions"); w.List(Sessions, (ww, vv) => ww.Object(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of identity-service.</summary>
    public sealed partial class PageResponseAccountDetailsLogin : IJsonObject
    {
        public List<AccountDetailsLogin> Items { get; set; }
        public long? NextCursor { get; set; }

        /// <summary>Reads one PageResponseAccountDetailsLogin, or null.</summary>
        public static PageResponseAccountDetailsLogin Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PageResponseAccountDetailsLogin();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "items": o.Items = r.ReadList(rr => AccountDetailsLogin.Read(rr)); break;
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

    /// <summary>A JSON object of identity-service.</summary>
    public sealed partial class RefreshRequest : IJsonObject
    {
        /// <summary>Send it after an update of the game. Empty = the version of the login (pattern [0-9A-Za-z._-]{1,20}; example "1.0.1")</summary>
        public string ClientVersion { get; set; }
        /// <summary>(length 0 to 100; example "17.Xl0…")</summary>
        public string RefreshToken { get; set; }

        /// <summary>Reads one RefreshRequest, or null.</summary>
        public static RefreshRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new RefreshRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "clientVersion": o.ClientVersion = r.ReadString(); break;
                    case "refreshToken": o.RefreshToken = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (ClientVersion != null) { w.Name("clientVersion"); w.String(ClientVersion); }
            if (RefreshToken != null) { w.Name("refreshToken"); w.String(RefreshToken); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of identity-service.</summary>
    public sealed partial class RegisterRequest : IJsonObject
    {
        /// <summary>(length 8 to 64; example "secret-123")</summary>
        public string Password { get; set; }
        /// <summary>(pattern [a-z0-9_]{4,20}; example "tank_hero")</summary>
        public string Username { get; set; }

        /// <summary>Reads one RegisterRequest, or null.</summary>
        public static RegisterRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new RegisterRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "password": o.Password = r.ReadString(); break;
                    case "username": o.Username = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Password != null) { w.Name("password"); w.String(Password); }
            if (Username != null) { w.Name("username"); w.String(Username); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of identity-service.</summary>
    public sealed partial class RegisterResponse : IJsonObject
    {
        public long? AccountId { get; set; }

        /// <summary>Reads one RegisterResponse, or null.</summary>
        public static RegisterResponse Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new RegisterResponse();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadNullableLong(); break;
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
