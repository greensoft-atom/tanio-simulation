using System;
using System.Collections.Generic;
using System.Threading;
using System.Threading.Tasks;
using Tanio.Client.Net;

namespace Tanio.Client.Tests
{
    /// <summary>A WebSocket for the tests: the test pushes what the server sends, and every send is kept.</summary>
    public sealed class FakeSocket : IWebSocket
    {
        readonly object gate = new object();
        readonly Queue<Func<SocketMessage>> incoming = new Queue<Func<SocketMessage>>();
        readonly SemaphoreSlim signal = new SemaphoreSlim(0);
        public readonly List<byte[]> Sent = new List<byte[]>();
        public string Url;
        public Exception ConnectError;
        public int ClosedWith = -1;
        public bool Aborted;
        /// <summary>A send waits for this, if set (a network that takes nothing); Abort fails it, as a real socket does.</summary>
        public TaskCompletionSource<bool> SendGate;
        /// <summary>The connect waits for this, if set (TLS takes its time); a cancel or Abort fails it.</summary>
        public TaskCompletionSource<bool> ConnectGate;
        /// <summary>Two sends at once (ClientWebSocket throws then): what was found.</summary>
        public readonly List<string> Overlaps = new List<string>();
        readonly SocketMessage message = new SocketMessage();
        readonly byte[] buffer = new byte[64 * 1024];
        int sending;

        /// <summary>A send (or a close) is under way now: with <see cref="SendGate"/>, a send waits at the gate.</summary>
        public bool Busy
        {
            get { return Volatile.Read(ref sending) > 0; }
        }

        public async Task ConnectAsync(string url, int timeoutSeconds, CancellationToken cancel)
        {
            Url = url;
            if (ConnectGate != null)
            {
                using (cancel.Register(() => ConnectGate.TrySetCanceled()))
                {
                    await ConnectGate.Task.ConfigureAwait(false);
                }
            }
            if (ConnectError != null) throw ConnectError;
        }

        /// <summary>Like SystemWebSocket: the same SocketMessage and buffer every time, so a caller that keeps them is found.</summary>
        public async Task<SocketMessage> ReceiveAsync(CancellationToken cancel)
        {
            await signal.WaitAsync(cancel).ConfigureAwait(false);
            Func<SocketMessage> next;
            lock (gate) next = incoming.Dequeue();
            SocketMessage m = next();
            if (m.Data != null)
            {
                Buffer.BlockCopy(m.Data, 0, buffer, 0, m.Count);
                for (int i = m.Count; i < m.Count + 16 && i < buffer.Length; i++) buffer[i] = 0xEE;
            }
            message.Kind = m.Kind;
            message.Data = m.Data == null ? null : buffer;
            message.Count = m.Count;
            message.CloseStatus = m.CloseStatus;
            message.CloseReason = m.CloseReason;
            return message;
        }

        public async Task SendAsync(ArraySegment<byte> data, bool text, CancellationToken cancel)
        {
            Begin("SendAsync");
            try
            {
                if (SendGate != null) await SendGate.Task.ConfigureAwait(false);
                var copy = new byte[data.Count];
                Buffer.BlockCopy(data.Array, data.Offset, copy, 0, data.Count);
                lock (gate) Sent.Add(copy);
            }
            finally
            {
                Interlocked.Decrement(ref sending);
            }
        }

        public Task CloseOutputAsync(int status, string reason, CancellationToken cancel)
        {
            Begin("CloseOutputAsync");
            lock (gate) ClosedWith = status;
            Interlocked.Decrement(ref sending);
            return Task.CompletedTask;
        }

        void Begin(string what)
        {
            if (Interlocked.Increment(ref sending) > 1)
            {
                lock (gate) Overlaps.Add(what);
            }
        }

        public void Abort()
        {
            lock (gate)
            {
                if (Aborted) return;
                Aborted = true;
            }
            if (SendGate != null) SendGate.TrySetException(new TanioNetworkException("aborted"));
            if (ConnectGate != null) ConnectGate.TrySetException(new TanioNetworkException("aborted"));
            Push(() => { throw new TanioNetworkException("aborted"); });
        }

        public void Dispose()
        {
        }

        public void Packet(byte[] packet)
        {
            Push(() => new SocketMessage { Kind = SocketMessageKind.Binary, Data = packet, Count = packet.Length });
        }

        public void Text(string text)
        {
            byte[] bytes = System.Text.Encoding.UTF8.GetBytes(text);
            Push(() => new SocketMessage { Kind = SocketMessageKind.Text, Data = bytes, Count = bytes.Length });
        }

        public void Close(int status, string reason = "")
        {
            Push(() => new SocketMessage { Kind = SocketMessageKind.Close, CloseStatus = status, CloseReason = reason });
        }

        public void Break()
        {
            Push(() => { throw new TanioNetworkException("the connection broke"); });
        }

        public List<byte[]> SentNow()
        {
            lock (gate) return new List<byte[]>(Sent);
        }

        void Push(Func<SocketMessage> message)
        {
            lock (gate) incoming.Enqueue(message);
            signal.Release();
        }
    }
}
