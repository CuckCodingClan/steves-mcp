package dev.ccc.stevesmcp.core.http;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.eclipse.jetty.http.HttpFields;
import org.eclipse.jetty.http.HttpHeader;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.server.handler.ErrorHandler;
import org.eclipse.jetty.util.Callback;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/** Fixed JSON for HTTP errors (not successful JSON-RPC or SSE responses). No URI or exception echo. */
public final class JsonHttpErrors extends ErrorHandler {
    private static final String JSON = "application/json";

    public static void write(HttpServletResponse response, int status) throws IOException {
        response.setStatus(status);
        response.setContentType(JSON);
        response.getWriter().write(body(status));
    }

    private static String body(int status) {
        String message = switch (status) {
            case 400 -> "bad request";
            case 401 -> "unauthorized";
            case 403 -> "forbidden";
            case 404 -> "not found";
            case 405 -> "method not allowed";
            case 413 -> "request body too large";
            case 503 -> "service unavailable";
            default -> status >= 500 ? "internal error" : "request rejected";
        };
        return "{\"error\":\"" + message + "\"}";
    }

    /** The SDK writes some HTTP errors directly rather than invoking sendError. */
    public static HttpServletResponse wrap(HttpServletResponse response) {
        return new HttpServletResponseWrapper(response) {
            private PrintWriter discarded;

            @Override
            public PrintWriter getWriter() throws IOException {
                if (getStatus() < 400) {
                    return super.getWriter();
                }
                if (discarded == null) {
                    write(response, getStatus());
                    discarded = new PrintWriter(Writer.nullWriter());
                }
                return discarded;
            }
        };
    }

    @Override
    protected void generateResponse(Request request, Response response, int code, String message, Throwable cause,
                                    Callback callback) {
        response.getHeaders().put(HttpHeader.CONTENT_TYPE, JSON);
        response.write(true, encodedBody(code), callback);
    }

    @Override
    public ByteBuffer badMessageError(int status, String reason, HttpFields.Mutable fields) {
        fields.put(HttpHeader.CONTENT_TYPE, JSON);
        return encodedBody(status);
    }

    private static ByteBuffer encodedBody(int status) {
        return ByteBuffer.wrap(body(status).getBytes(StandardCharsets.UTF_8));
    }
}
