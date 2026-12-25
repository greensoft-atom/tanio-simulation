using System;
using System.Net.WebSockets;
using System.Threading;
using System.Threading.Tasks;

namespace Tanio.Client.Net
{
    public enum SocketMessageKind { Binary, Text, Close }

    /// <summary>One whole message of a WebSocket, or its close.</summary>
    public sealed class SocketMessage
    {
        public SocketMessageKind Kind;
        /// <summary>The bytes: Data[0 … Count). The socket may use the array again at the next receive.</summary>
        public byte[] Data;
        public int Count;
        /// <summary>For a close: the status (1005 if the close had none) and the reason.</summary>
        public int CloseStatus;
        public string CloseReason = "";
    }

    /// <summary>
    /// A WebSocket as both sockets of the game need it (docs/backend/csharp-client.md §1): whole messages, the close status
    /// and reason, a connect timeout, the error of a failed send. One receive and one send at a time.
    /// </summary>
    public interface IWebSocket : IDisposable
    {
        /// <summary>Throws TanioNetworkException if there is no connection within the time (its text has the HTTP status of a refused handshake).</summary>
        Task ConnectAsync(string url, int timeoutSeconds, CancellationToken cancel);

        /// <summary>The next whole message; a Close of the server too. Throws TanioNetworkException when the connection breaks.</summary>
        Task<SocketMessage> ReceiveAsync(CancellationToken cancel);

        Task SendAsync(ArraySegment<byte> data, bool text, CancellationToken cancel);

        /// <summary>Sends the own Close: the answer to the server's Close, or the start of one.</summary>
        Task CloseOutputAsync(int status, string reason, CancellationToken cancel);

        /// <summary>Ends the connection at once, without a Close; a waiting receive throws.</summary>
        void Abort();
    }

    /// <summary><see cref="IWebSocket"/> with System.Net.WebSockets.ClientWebSocket, which Unity 2019 has on Android and iOS.</summary>
    public sealed class SystemWebSocket : IWebSocket
    {
        /// <summary>A message may have at most so many bytes (the game's packets have a few KB).</summary>
        public const int MaxMessage = 1 << 20;

        readonly ClientWebSocket socket = new ClientWebSocket();
        readonly SocketMessage message = new SocketMessage();
        byte[] buffer = new byte[16 * 1024];

        /// <summary>
        /// Connects within <paramref name="timeoutSeconds"/>, also where Mono's DNS lookup or TLS handshake doesn't heed the token:
        /// then the socket is aborted. A cancel throws OperationCanceledException; the errors never show the query of the URL (the
        /// lobby's token is in it).
        /// </summary>
        public async Task ConnectAsync(string url, int timeoutSeconds, CancellationToken cancel)
        {
            string shown = WithoutQuery(url);
            using (var time = CancellationTokenSource.CreateLinkedTokenSource(cancel))
            {
                time.CancelAfter(TimeSpan.FromSeconds(timeoutSeconds));
                Task connect;
                try
                {
                    connect = socket.ConnectAsync(new Uri(url), time.Token);
                }
                catch (Exception e)
                {
                    throw new TanioNetworkException("no connection to " + shown + ": " + Text(e), e);
                }
                var over = new TaskCompletionSource<bool>(TaskCreationOptions.RunContinuationsAsynchronously);
                using (time.Token.Register(() => over.TrySetResult(true)))
                {
                    if (await Task.WhenAny(connect, over.Task).ConfigureAwait(false) != connect)
                    {
                        Task observed = connect.ContinueWith(t => { var ignored = t.Exception; }, TaskContinuationOptions.OnlyOnFaulted);
                        Abort();
                        if (cancel.IsCancellationRequested) throw new OperationCanceledException(cancel);
                        throw new TanioNetworkException("no connection to " + shown + " within " + timeoutSeconds + " s");
                    }
                }
                try
                {
                    await connect.ConfigureAwait(false);
                }
                catch (Exception e)
                {
                    if (cancel.IsCancellationRequested) throw new OperationCanceledException(cancel);
                    if (time.IsCancellationRequested) throw new TanioNetworkException("no connection to " + shown + " within " + timeoutSeconds + " s", e);
                    throw new TanioNetworkException("no connection to " + shown + ": " + Text(e), e);
                }
            }
        }

        /// <summary>The URL for a message: without its query string.</summary>
        internal static string WithoutQuery(string url)
        {
            if (url == null) return "";
            int q = url.IndexOf('?');
            return q < 0 ? url : url.Substring(0, q) + "?…";
        }

        public async Task<SocketMessage> ReceiveAsync(CancellationToken cancel)
        {
            int count = 0;
            while (true)
            {
                if (count == buffer.Length)
                {
                    if (buffer.Length >= MaxMessage) throw new TanioNetworkException("a message above " + MaxMessage + " bytes");
                    Array.Resize(ref buffer, buffer.Length * 2);
                }
                WebSocketReceiveResult part;
                try
                {
                    part = await socket.ReceiveAsync(new ArraySegment<byte>(buffer, count, buffer.Length - count), cancel).ConfigureAwait(false);
                }
                catch (OperationCanceledException)
                {
                    throw;
                }
                catch (Exception e)
                {
                    throw new TanioNetworkException("the connection broke: " + Text(e), e);
                }
                if (part.MessageType == WebSocketMessageType.Close)
                {
                    message.Kind = SocketMessageKind.Close;
                    message.Data = buffer;
                    message.Count = 0;
                    message.CloseStatus = socket.CloseStatus.HasValue ? (int)socket.CloseStatus.Value : 1005;
                    message.CloseReason = socket.CloseStatusDescription ?? "";
                    return message;
                }
                count += part.Count;
                if (part.EndOfMessage)
                {
                    message.Kind = part.MessageType == WebSocketMessageType.Text ? SocketMessageKind.Text : SocketMessageKind.Binary;
                    message.Data = buffer;
                    message.Count = count;
                    message.CloseStatus = 0;
                    message.CloseReason = "";
                    return message;
                }
            }
        }

        public async Task SendAsync(ArraySegment<byte> data, bool text, CancellationToken cancel)
        {
            try
            {
                var type = text ? WebSocketMessageType.Text : WebSocketMessageType.Binary;
                await socket.SendAsync(data, type, true, cancel).ConfigureAwait(false);
            }
            catch (OperationCanceledException)
            {
                throw;
            }
            catch (Exception e)
            {
                throw new TanioNetworkException("a send failed: " + Text(e), e);
            }
        }

        public async Task CloseOutputAsync(int status, string reason, CancellationToken cancel)
        {
            try
            {
                if (socket.State == WebSocketState.Open || socket.State == WebSocketState.CloseReceived)
                {
                    await socket.CloseOutputAsync((WebSocketCloseStatus)status, reason ?? "", cancel).ConfigureAwait(false);
                }
            }
            catch (OperationCanceledException)
            {
                throw;
            }
            catch (Exception e)
            {
                throw new TanioNetworkException("the close failed: " + Text(e), e);
            }
        }

        public void Abort()
        {
            socket.Abort();
        }

        public void Dispose()
        {
            socket.Dispose();
        }

        /// <summary>The messages of the exception and its causes: the HTTP status of a refused handshake is in an inner one.</summary>
        static string Text(Exception e)
        {
            string text = e.Message;
            for (Exception inner = e.InnerException; inner != null; inner = inner.InnerException) text += " / " + inner.Message;
            return text;
        }
    }
}
