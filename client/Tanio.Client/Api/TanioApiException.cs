using System;
using Tanio.Client.Json;

namespace Tanio.Client.Api
{
    /// <summary>
    /// The server refused: <c>{"error": {"code", "message", "requestId"}}</c> of a REST call, or the <c>error</c> of a lobby message.
    /// Switch on <see cref="Code"/> (<see cref="ErrorCodes"/>). An answer that isn't such JSON (nginx's own pages for 404, 413,
    /// 429, 502, 504) has the code <c>HTTP_&lt;status&gt;</c>.
    /// </summary>
    public sealed class TanioApiException : Exception
    {
        public TanioApiException(int httpStatus, string code, string message, string requestId, JsonValue data)
            : base(code + ": " + message)
        {
            HttpStatus = httpStatus;
            Code = code;
            ServerMessage = message;
            RequestId = requestId;
            Details = data ?? JsonValue.Null;
        }

        /// <summary>The HTTP status; 0 for an error of the lobby socket.</summary>
        public int HttpStatus { get; private set; }

        public string Code { get; private set; }

        /// <summary>The text of the server, for the log (not for the player: show your own text for the code).</summary>
        public string ServerMessage { get; private set; }

        /// <summary>The id of the request in the server logs and in nginx's log; give it with a bug report.</summary>
        public string RequestId { get; private set; }

        /// <summary>The whole error object, for extra fields such as the accountIds of PARTY_NOT_READY.</summary>
        public JsonValue Details { get; private set; }

        /// <summary>Reads the error of an answer that isn't 2xx.</summary>
        public static TanioApiException FromAnswer(int status, string body, string requestIdHeader)
        {
            JsonValue error = JsonValue.Null;
            try
            {
                if (!string.IsNullOrEmpty(body) && body.TrimStart().StartsWith("{", StringComparison.Ordinal))
                {
                    error = JsonValue.Parse(body)["error"];
                }
            }
            catch (JsonException)
            {
                error = JsonValue.Null;
            }
            string code = error["code"].AsString();
            if (code == null)
            {
                return new TanioApiException(status, ErrorCodes.Http(status), "the answer has no error code (status " + status + ")",
                    requestIdHeader, JsonValue.Null);
            }
            return new TanioApiException(status, code, error["message"].AsString() ?? "", error["requestId"].AsString() ?? requestIdHeader,
                error);
        }
    }
}
