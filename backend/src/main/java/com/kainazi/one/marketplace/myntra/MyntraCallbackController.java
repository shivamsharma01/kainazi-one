package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public (no JWT) Myntra callback receiver, authenticated by the per-connection x-api-key.
 * Stores the raw body only; event schemas are not documented, so no order is created or mutated.
 */
@RestController
@RequestMapping("/api/marketplace/myntra/callbacks")
public class MyntraCallbackController {

    private final MyntraCallbackService callbacks;

    public MyntraCallbackController(MyntraCallbackService callbacks) {
        this.callbacks = callbacks;
    }

    @PostMapping("/{connectionId}")
    public MyntraDtos.CallbackAck receive(@PathVariable UUID connectionId, HttpServletRequest request)
            throws IOException {
        // Authenticate BEFORE reading the body so unauthenticated callers cannot make us buffer payloads.
        ChannelConnection connection = callbacks.authenticate(connectionId, request.getHeader(MyntraCallbackAuth.HEADER));
        int max = callbacks.maxBytes();
        if (request.getContentLengthLong() > max) {
            throw new ApiException(413, "Callback body exceeds " + max + " bytes");
        }
        byte[] body;
        try (InputStream in = request.getInputStream()) {
            body = in.readNBytes(max + 1);
        }
        if (body.length > max) {
            throw new ApiException(413, "Callback body exceeds " + max + " bytes");
        }
        return callbacks.capture(connection, request.getContentType(), body);
    }
}
