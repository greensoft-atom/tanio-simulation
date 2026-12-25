using System;
using System.Collections.Generic;
using System.Net;
using System.Net.Http;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using Tanio.Client.Net;

namespace Tanio.Client.Tests
{
    /// <summary>
    /// The HTTP transport of the tests and tools, with HttpClient. The game uses UnityWebRequestTransport (client/unity): Unity
    /// with the API level .NET 4.x would need an extra reference for System.Net.Http, and UnityWebRequest uses the phone's own
    /// network stack (csharp-client.md §1).
    /// </summary>
    public sealed class HttpClientTransport : IHttpTransport
    {
        static readonly HttpClient Client = new HttpClient(new HttpClientHandler
        {
            AllowAutoRedirect = false,
            AutomaticDecompression = DecompressionMethods.GZip | DecompressionMethods.Deflate,
        })
        { Timeout = Timeout.InfiniteTimeSpan };

        /// <summary>How many answers had each status (the tests look at the 304s).</summary>
        public readonly Dictionary<int, int> Statuses = new Dictionary<int, int>();

        public async Task<HttpResponseData> SendAsync(HttpRequestData request, CancellationToken cancel)
        {
            using (var timeout = CancellationTokenSource.CreateLinkedTokenSource(cancel))
            {
                timeout.CancelAfter(TimeSpan.FromSeconds(request.TimeoutSeconds));
                var message = new HttpRequestMessage(new HttpMethod(request.Method), request.Url);
                if (request.Body != null) message.Content = new StringContent(request.Body, Encoding.UTF8, "application/json");
                foreach (KeyValuePair<string, string> header in request.Headers)
                {
                    if (header.Key.Equals("Content-Type", StringComparison.OrdinalIgnoreCase)) continue;
                    message.Headers.TryAddWithoutValidation(header.Key, header.Value);
                }
                try
                {
                    using (HttpResponseMessage answer = await Client.SendAsync(message, timeout.Token).ConfigureAwait(false))
                    {
                        var data = new HttpResponseData { Status = (int)answer.StatusCode };
                        data.Body = answer.Content == null ? "" : await answer.Content.ReadAsStringAsync().ConfigureAwait(false);
                        foreach (KeyValuePair<string, IEnumerable<string>> header in answer.Headers)
                        {
                            data.Headers[header.Key] = string.Join(",", header.Value);
                        }
                        if (answer.Content != null)
                        {
                            foreach (KeyValuePair<string, IEnumerable<string>> header in answer.Content.Headers)
                            {
                                data.Headers[header.Key] = string.Join(",", header.Value);
                            }
                        }
                        lock (Statuses)
                        {
                            int count;
                            Statuses.TryGetValue(data.Status, out count);
                            Statuses[data.Status] = count + 1;
                        }
                        return data;
                    }
                }
                catch (OperationCanceledException e)
                {
                    if (cancel.IsCancellationRequested) throw;
                    throw new TanioNetworkException("no answer within " + request.TimeoutSeconds + " s", e);
                }
                catch (HttpRequestException e)
                {
                    throw new TanioNetworkException(e.Message, e);
                }
            }
        }
    }

    /// <summary>A transport for the tests: <see cref="Handle"/> answers every request, and every request is kept.</summary>
    public sealed class FakeHttp : IHttpTransport
    {
        public readonly List<HttpRequestData> Requests = new List<HttpRequestData>();
        public Func<HttpRequestData, Task<HttpResponseData>> Handle;

        public Task<HttpResponseData> SendAsync(HttpRequestData request, CancellationToken cancel)
        {
            lock (Requests) Requests.Add(request);
            return Handle(request);
        }

        public int Count(string pathPart)
        {
            lock (Requests) return Requests.FindAll(r => r.Url.Contains(pathPart)).Count;
        }

        public static Task<HttpResponseData> Json(int status, string json, params string[] headers)
        {
            var answer = new HttpResponseData { Status = status, Body = json.Replace('\'', '"') };
            for (int i = 0; i + 1 < headers.Length; i += 2) answer.Headers[headers[i]] = headers[i + 1];
            return Task.FromResult(answer);
        }

        public static Task<HttpResponseData> Error(int status, string code)
        {
            return Json(status, "{'error':{'code':'" + code + "','message':'test','requestId':'r-1'}}");
        }

        public static string Tokens(string access, string refresh, long expiresIn = 1800, long account = 42)
        {
            return "{'accessToken':'" + access + "','refreshToken':'" + refresh + "','expiresIn':" + expiresIn + ",'accountId':" + account + "}";
        }
    }
}
