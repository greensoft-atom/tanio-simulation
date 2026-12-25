using System;
using System.Collections.Generic;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using Tanio.Client.Net;
using UnityEngine;
using UnityEngine.Networking;

namespace Tanio.Client.Unity
{
    /// <summary>
    /// The game's <see cref="IHttpTransport"/> (csharp-client.md §7): one <c>UnityWebRequest</c> per call, on the main thread (a
    /// call from another thread is moved there). Every answer, also 4xx and 5xx, goes back with its status, body and headers; only
    /// no answer (no network, the timeout, an abort) throws <see cref="TanioNetworkException"/>, and a cancel throws
    /// OperationCanceledException. Make it on the main thread, for example in <c>Awake</c>.
    /// </summary>
    public sealed class UnityWebRequestTransport : IHttpTransport
    {
        readonly SynchronizationContext main;
        readonly int mainThread;

        public UnityWebRequestTransport()
        {
            main = SynchronizationContext.Current;
            mainThread = Thread.CurrentThread.ManagedThreadId;
            if (main == null) throw new InvalidOperationException("Make the UnityWebRequestTransport on Unity's main thread");
        }

        public Task<HttpResponseData> SendAsync(HttpRequestData request, CancellationToken cancel)
        {
            var done = new TaskCompletionSource<HttpResponseData>(TaskCreationOptions.RunContinuationsAsynchronously);
            if (Thread.CurrentThread.ManagedThreadId == mainThread) Begin(request, cancel, done);
            else main.Post(_ => Begin(request, cancel, done), null);
            return done.Task;
        }

        void Begin(HttpRequestData request, CancellationToken cancel, TaskCompletionSource<HttpResponseData> done)
        {
            if (cancel.IsCancellationRequested)
            {
                done.TrySetCanceled(cancel);
                return;
            }
            UnityWebRequest www = null;
            UnityWebRequestAsyncOperation operation;
            try
            {
                www = new UnityWebRequest(request.Url, request.Method);
                www.downloadHandler = new DownloadHandlerBuffer(); // also for DELETE and 204: the error bodies arrive
                if (request.Body != null)
                {
                    www.uploadHandler = new UploadHandlerRaw(Encoding.UTF8.GetBytes(request.Body));
                    www.uploadHandler.contentType = "application/json; charset=utf-8";
                }
                foreach (KeyValuePair<string, string> header in request.Headers)
                {
                    if (header.Key.Equals("Content-Type", StringComparison.OrdinalIgnoreCase)) continue; // the upload handler's
                    www.SetRequestHeader(header.Key, header.Value);
                }
                www.timeout = request.TimeoutSeconds;
                www.useHttpContinue = false; // no wait for "100 Continue" before a body
                operation = www.SendWebRequest();
            }
            catch (Exception e)
            {
                if (www != null) www.Dispose();
                done.TrySetException(new TanioNetworkException("the request can't be made: " + e.Message, e));
                return;
            }
            CancellationTokenRegistration registration = default(CancellationTokenRegistration);
            if (cancel.CanBeCanceled)
            {
                registration = cancel.Register(() =>
                {
                    done.TrySetCanceled(cancel); // the caller stops waiting at once, also while the main thread is paused
                    main.Post(_ => Abort(www), null);
                });
            }
            operation.completed += _ => // at once if it is done already (AsyncOperation.completed)
            {
                registration.Dispose();
                Finish(www, request, cancel, done);
            };
        }

        static void Abort(UnityWebRequest www)
        {
            try
            {
                www.Abort();
            }
            catch (Exception)
            {
                // finished and disposed meanwhile
            }
        }

        static void Finish(UnityWebRequest www, HttpRequestData request, CancellationToken cancel, TaskCompletionSource<HttpResponseData> done)
        {
            try
            {
                if (cancel.IsCancellationRequested)
                {
                    done.TrySetCanceled(cancel);
                    return;
                }
                // Unity 2019: isNetworkError (no answer: DNS, TLS, the timeout, an abort); isHttpError is a status, an answer for us
                if (www.isNetworkError || www.responseCode <= 0)
                {
                    done.TrySetException(new TanioNetworkException("no answer from " + Shown(request.Url) + ": " + www.error));
                    return;
                }
                var answer = new HttpResponseData { Status = (int)www.responseCode };
                answer.Body = www.downloadHandler == null ? "" : www.downloadHandler.text ?? "";
                Dictionary<string, string> headers = www.GetResponseHeaders();
                if (headers != null)
                {
                    foreach (KeyValuePair<string, string> header in headers) answer.Headers[header.Key] = header.Value;
                }
                done.TrySetResult(answer);
            }
            catch (Exception e)
            {
                done.TrySetException(new TanioNetworkException("the answer can't be read: " + e.Message, e));
            }
            finally
            {
                www.Dispose();
            }
        }

        /// <summary>The URL for a message, without its query.</summary>
        static string Shown(string url)
        {
            int q = url.IndexOf('?');
            return q < 0 ? url : url.Substring(0, q);
        }
    }
}
