using System;
using System.Threading.Tasks;
using Tanio.Client.Api;
using Tanio.Client.Game;
using Tanio.Client.Lobby;
using Tanio.Client.Net;
using UnityEngine;

namespace Tanio.Client.Unity
{
    /// <summary>
    /// The whole way once (csharp-client.md §7): config, login, me, the lobby socket, /play, the game socket, an input every
    /// step, Leave. Put it on an object of an empty scene, fill in the fields in the Inspector, press Play, and read the Console.
    /// A real game keeps <see cref="TanioApi"/> and <see cref="LobbyConnection"/> in an object that survives scene loads.
    /// </summary>
    public sealed class TanioExample : MonoBehaviour
    {
        public string BaseUrl = "https://dev.example.com";
        public string Username = "";
        public string Password = "";
        public string Mode = "FFA";

        /// <summary>The version of the game data built into the app (game-protocol.md §3.6).</summary>
        public int GameDataVersion = 1;

        /// <summary>Seconds in the room before Leave.</summary>
        public float PlaySeconds = 20;

        TanioApi api;
        LobbyConnection lobby;
        GameConnection game;
        readonly StepClock clock = new StepClock();
        Action<LobbyMessage> onLobby;
        Action<ServerMessage> onGame;
        float leaveAt;

        void Awake()
        {
            TanioLog.Warn = message => Debug.LogWarning(message);
            onLobby = OnLobby; // once: a method group would make a new delegate every frame
            onGame = OnGame;
            var options = new TanioOptions { BaseUrl = BaseUrl, ClientVersion = Application.version, GameDataVersion = GameDataVersion };
            api = new TanioApi(options, new UnityWebRequestTransport(), new PlayerPrefsTokenStore());
            api.LoggedOut += () => Debug.Log("Tanio: logged out, show the login");
            api.UpdateNeeded += e => Debug.Log("Tanio: the app must be updated (" + e.Code + ")");
            api.Maintenance += e => Debug.Log("Tanio: maintenance, try later (" + e.ServerMessage + ")");
        }

        async void Start()
        {
            try
            {
                ClientConfig config = await api.Config.ConfigAsync();
                Debug.Log("Tanio: the server's game data " + config.GameDataVersion + ", this app's " + GameDataVersion);
                if (!api.IsLoggedIn)
                {
                    await api.Auth.LoginAsync(new LoginRequest { Username = Username, Password = Password, ClientVersion = Application.version });
                }
                MyProfile me = await api.Me.MeAsync();
                Debug.Log("Tanio: logged in as " + me.Nickname + ", level " + me.Level);

                lobby = new LobbyConnection(api);
                lobby.Start();

                PlayAnswer ticket = await api.Play.PlayAsync(new PlayRequest { Mode = Mode, GameDataVersion = GameDataVersion });
                game = new GameConnection(api.Options);
                await game.ConnectAsync(ticket.WsPath, ticket.Ticket);
                clock.Reset();
                leaveAt = Time.time + PlaySeconds;
            }
            catch (TanioApiException e)
            {
                Debug.LogWarning("Tanio: refused: " + e.Code + " " + e.ServerMessage + " (request " + e.RequestId + ")");
            }
            catch (TanioNetworkException e)
            {
                Debug.LogWarning("Tanio: no connection: " + e.Message);
            }
        }

        void Update()
        {
            if (lobby != null) lobby.Poll(onLobby);
            if (game == null) return;
            game.Poll(onGame);
            int steps = clock.Advance(Time.unscaledDeltaTime);
            for (int i = 0; i < steps; i++)
            {
                // a real game predicts its own tank with this seq and corrects it with SelfMotion and Tick.AckSeq (§8.2)
                game.SendInput(Input.GetAxis("Horizontal"), Input.GetAxis("Vertical"), 90f, Input.GetButton("Fire1"));
            }
            if (leaveAt > 0 && Time.time > leaveAt)
            {
                leaveAt = 0;
                game.Leave();
            }
        }

        void OnLobby(LobbyMessage m)
        {
            var hello = m as HelloPush;
            if (hello != null) Debug.Log("Tanio lobby: hello, " + (hello.Friends == null ? 0 : hello.Friends.Count) + " friends");
            else if (m is LobbyReconnecting) Debug.Log("Tanio lobby: reconnecting: " + ((LobbyReconnecting)m).Text);
            else if (m is LobbyStopped) Debug.Log("Tanio lobby: stopped: " + ((LobbyStopped)m).Reason);
            else Debug.Log("Tanio lobby: " + m);
        }

        void OnGame(ServerMessage m)
        {
            var welcome = m as Welcome;
            if (welcome != null)
            {
                Debug.Log("Tanio game: welcome to room " + welcome.RoomId + ", my tank " + welcome.YourTankId);
                if (welcome.GameDataVersion != GameDataVersion) Debug.Log("Tanio game: other game data: the app needs an update");
                return;
            }
            var life = m as LifeEnd;
            if (life != null) Debug.Log("Tanio game: the life ended (" + life.Reason + "), score " + life.Score);
            var closed = m as GameClosed;
            if (closed != null)
            {
                Debug.Log("Tanio game: closed: " + closed.Reason + " " + closed.Text);
                game.Dispose();
                game = null;
            }
        }

        void OnApplicationPause(bool paused)
        {
            // AWAY for the friends while the app is in the background (lobby.md §7)
            if (lobby != null && lobby.IsOpen) Observe(lobby.PresenceSetAsync(paused ? PresenceStatus.Away : PresenceStatus.Online));
        }

        static async void Observe(Task task)
        {
            try
            {
                await task;
            }
            catch (Exception e)
            {
                Debug.LogWarning("Tanio lobby: " + e.Message);
            }
        }

        void OnDestroy()
        {
            // in the Editor, sockets live on after Play mode ends
            if (game != null) game.Dispose();
            if (lobby != null) lobby.Dispose();
        }
    }
}
