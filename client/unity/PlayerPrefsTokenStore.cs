using System;
using Tanio.Client.Api;
using Tanio.Client.Json;
using UnityEngine;

namespace Tanio.Client.Unity
{
    /// <summary>
    /// <see cref="ITokenStore"/> in <c>PlayerPrefs</c>, written at once with <c>PlayerPrefs.Save()</c> (a phone may kill the app
    /// any time, and a lost refresh token means a new login). The library calls it on the main thread. PlayerPrefs aren't
    /// encrypted: for a stronger store (the iOS Keychain, the Android Keystore) write another ITokenStore with a plugin.
    /// </summary>
    public sealed class PlayerPrefsTokenStore : ITokenStore
    {
        readonly string key;

        /// <param name="key">the PlayerPrefs key; another one per server, if the app can switch servers</param>
        public PlayerPrefsTokenStore(string key = "tanio.tokens")
        {
            this.key = key;
        }

        public TokenSet Load()
        {
            string json = PlayerPrefs.GetString(key, "");
            if (string.IsNullOrEmpty(json)) return null;
            try
            {
                JsonValue v = JsonValue.Parse(json);
                DateTime expires;
                if (!JsonTime.TryParse(v["accessExpiresAt"].AsString(), out expires)) return null;
                var tokens = new TokenSet
                {
                    AccessToken = v["accessToken"].AsString(),
                    RefreshToken = v["refreshToken"].AsString(),
                    AccessExpiresAt = expires,
                    AccountId = v["accountId"].AsLong(),
                };
                return string.IsNullOrEmpty(tokens.RefreshToken) ? null : tokens;
            }
            catch (Exception e)
            {
                // broken, or of another version: a new login, never an app that can't start
                Debug.LogWarning("Tanio: the stored tokens can't be read, a new login is needed: " + e.Message);
                PlayerPrefs.DeleteKey(key);
                return null;
            }
        }

        public void Save(TokenSet tokens)
        {
            if (tokens == null)
            {
                Clear();
                return;
            }
            var w = new JsonWriter();
            w.BeginObject()
                .Name("accessToken").String(tokens.AccessToken)
                .Name("refreshToken").String(tokens.RefreshToken)
                .Name("accessExpiresAt").String(JsonTime.Format(tokens.AccessExpiresAt))
                .Name("accountId").Long(tokens.AccountId)
                .EndObject();
            PlayerPrefs.SetString(key, w.ToString());
            PlayerPrefs.Save();
        }

        public void Clear()
        {
            PlayerPrefs.DeleteKey(key);
            PlayerPrefs.Save();
        }
    }
}
