package io.tanio.gameserver.net;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.QueryStringDecoder;
import io.tanio.gameserver.api.ApiResponse;
import io.tanio.gameserver.api.InternalApi;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Plain HTTP requests on the game port: /internal/** with the header X-Internal-Token (services.md §2). nginx never forwards them.
 * The WebSocket path is taken by Netty's WebSocket handler before this one.
 */
@ChannelHandler.Sharable
final class InternalHttpHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    static final String TOKEN_HEADER = "X-Internal-Token";
    private static final String REQUEST_ID_HEADER = "X-Request-Id";
    private static final Pattern VALID_REQUEST_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");

    private final InternalApi api;
    private final byte[] token;

    InternalHttpHandler(InternalApi api, String internalToken) {
        this.api = api;
        this.token = internalToken.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest request) {
        String requestId = request.headers().get(REQUEST_ID_HEADER);
        if (requestId == null || !VALID_REQUEST_ID.matcher(requestId).matches()) {
            requestId = UUID.randomUUID().toString().replace("-", "");
        }
        boolean keepAlive = HttpUtil.isKeepAlive(request);
        String path = new QueryStringDecoder(request.uri()).path();
        if (!path.startsWith("/internal/")) {
            write(ctx, api.errorResponse(404, "NOT_FOUND", "There's no " + path, requestId), requestId, keepAlive);
            return;
        }
        if (!tokenIsRight(request.headers().get(TOKEN_HEADER))) {
            write(ctx, api.errorResponse(401, "AUTH_REQUIRED", TOKEN_HEADER + " is missing or wrong", requestId), requestId, keepAlive);
            return;
        }
        byte[] body = ByteBufUtil.getBytes(request.content());
        String id = requestId;
        api.handle(request.method().name(), path, body, requestId).whenComplete((response, error) -> {
            ApiResponse answer = error == null ? response : api.errorResponse(500, "INTERNAL_ERROR", "Something went wrong", id);
            write(ctx, answer, id, keepAlive);
        });
    }

    private boolean tokenIsRight(String sent) {
        return sent != null && MessageDigest.isEqual(token, sent.getBytes(StandardCharsets.UTF_8));
    }

    private static void write(ChannelHandlerContext ctx, ApiResponse answer, String requestId, boolean keepAlive) {
        FullHttpResponse response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.valueOf(answer.getStatus()),
                Unpooled.wrappedBuffer(answer.getBody()));
        response.headers()
                .set(HttpHeaderNames.CONTENT_TYPE, HttpHeaderValues.APPLICATION_JSON)
                .set(HttpHeaderNames.CONTENT_LENGTH, answer.getBody().length)
                .set(REQUEST_ID_HEADER, requestId);
        if (keepAlive) {
            response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.KEEP_ALIVE);
            ctx.writeAndFlush(response);
        } else {
            ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
        }
    }
}
