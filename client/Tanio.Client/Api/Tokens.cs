using System;

namespace Tanio.Client.Api
{
    /// <summary>The tokens of the logged-in player (http-api.md "refresh token").</summary>
    public sealed class TokenSet
    {
        public string AccessToken;
        public string RefreshToken;

        /// <summary>When the access token ends, in UTC (the time of the answer + expiresIn).</summary>
        public DateTime AccessExpiresAt;

        public long AccountId;

        public TokenSet Copy()
        {
            return (TokenSet)MemberwiseClone();
        }
    }

    /// <summary>
    /// Keeps the tokens between starts of the app. Called on the main thread. <see cref="Save"/> must write at once (in Unity:
    /// <c>PlayerPrefs.Save()</c>): every refresh token works only once, so an app killed after a refresh must find the new one.
    /// </summary>
    public interface ITokenStore
    {
        /// <summary>The saved tokens, or null.</summary>
        TokenSet Load();

        void Save(TokenSet tokens);

        void Clear();
    }

    /// <summary>Keeps the tokens in memory only (tests, tools).</summary>
    public sealed class MemoryTokenStore : ITokenStore
    {
        TokenSet tokens;

        public TokenSet Load()
        {
            return tokens == null ? null : tokens.Copy();
        }

        public void Save(TokenSet tokens)
        {
            this.tokens = tokens.Copy();
        }

        public void Clear()
        {
            tokens = null;
        }
    }

    /// <summary>The key of a request that spends or gives something (http-api.md "Idempotency-Key").</summary>
    public static class IdempotencyKey
    {
        /// <summary>
        /// A new key. Make it when the player presses the button, and send the same key again when you repeat the request after
        /// a lost answer: the server then gives the first answer again and nothing is paid twice.
        /// </summary>
        public static string New()
        {
            return Guid.NewGuid().ToString();
        }
    }
}
