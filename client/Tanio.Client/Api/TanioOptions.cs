using System;

namespace Tanio.Client.Api
{
    /// <summary>The settings of the client (docs/backend/csharp-client.md §4.1).</summary>
    public sealed class TanioOptions
    {
        /// <summary>nginx, for example https://game.example.com: every REST path and both sockets are under it.</summary>
        public string BaseUrl = "";

        /// <summary>
        /// The version of this app, as in the store (Unity: Application.version): needed, 1 to 16 of 0-9 A-Z a-z . _ -. Sent at
        /// login (when LoginRequest.ClientVersion is null) and refresh, in the lobby URL and in the game's Hello; the server
        /// knows the lowest one it takes.
        /// </summary>
        public string ClientVersion;

        /// <summary>
        /// The version of the game data built into this app: for /play (when PlayRequest.GameDataVersion is 0), the lobby socket
        /// and the check of Welcome (game-protocol.md §3.6). Not the server's: GET /config says whether an update is needed.
        /// </summary>
        public int GameDataVersion;

        /// <summary>The time a REST call may take.</summary>
        public int TimeoutSeconds = 15;

        /// <summary>A call refreshes the token first if it ends within this time.</summary>
        public TimeSpan RefreshBefore = TimeSpan.FromMinutes(2);

        /// <summary>The URL of a socket path: https → wss, http → ws.</summary>
        public string SocketUrl(string path)
        {
            string url = BaseUrl.TrimEnd('/') + path;
            if (url.StartsWith("https://", StringComparison.OrdinalIgnoreCase)) return "wss://" + url.Substring(8);
            if (url.StartsWith("http://", StringComparison.OrdinalIgnoreCase)) return "ws://" + url.Substring(7);
            return url;
        }
    }
}
