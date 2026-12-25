using System;
using System.Collections.Generic;
using System.Threading;
using System.Threading.Tasks;

namespace Tanio.Client.Net
{
    /// <summary>One HTTP request of the REST client. The body is JSON text or null.</summary>
    public sealed class HttpRequestData
    {
        public string Method;
        public string Url;
        public readonly Dictionary<string, string> Headers = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        public string Body;
        public int TimeoutSeconds = 15;
    }

    /// <summary>Any answer of the server, also 4xx and 5xx, with its body (empty, not null, if there was none).</summary>
    public sealed class HttpResponseData
    {
        public int Status;
        public string Body = "";
        public readonly Dictionary<string, string> Headers = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);

        public string Header(string name)
        {
            string value;
            return Headers.TryGetValue(name, out value) ? value : null;
        }
    }

    /// <summary>
    /// Sends HTTP requests: <c>UnityWebRequestTransport</c> in the game (client/unity), <c>HttpClientTransport</c> in the tests.
    /// Returns every answer that came, whatever its status. No answer (no network, a timeout) throws
    /// <see cref="TanioNetworkException"/>; a cancel by the token throws OperationCanceledException. May be called on any thread: a
    /// transport that needs the main thread moves the call there.
    /// </summary>
    public interface IHttpTransport
    {
        Task<HttpResponseData> SendAsync(HttpRequestData request, CancellationToken cancel);
    }

    /// <summary>No answer: no network, a timeout, a closed socket.</summary>
    public sealed class TanioNetworkException : Exception
    {
        public TanioNetworkException(string message, Exception cause = null) : base(message, cause) { }
    }
}
