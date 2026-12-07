package com.example.buddychat.network.ws;

import android.util.Log;
import androidx.annotation.NonNull;

import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

import com.example.buddychat.chat.StatusController;
import com.example.buddychat.utils.UiUtils;

// ================================================================================
// Handles the WebSocket responses (NOT static)
// ================================================================================
// This is a helper class for ChatSocketManager -- implements all of the WebSocketListener methods
// UI updates, logs, start/end button
public final class ChatUICallbacks extends WebSocketListener {
    private static final String TAG  = "[DPU_ChatListener]";

    // Store the number of retries left for this specific connection attempt
    private final int retriesRemaining;

    // Constructor: Now accepts the retry count
    public ChatUICallbacks(int retriesRemaining) {
        this.retriesRemaining = retriesRemaining;
    }

    // --------------------------------------------------------------------------------
    // ChatListener
    // --------------------------------------------------------------------------------
    @Override public void onOpen(@NonNull WebSocket ws, @NonNull Response res) {
        Log.d(TAG, String.format("%s WebSocket successfully opened, response: %s", TAG, res));
        StatusController.startSuccess(); // Tell StatusController we succeeded
        UiUtils.showToast("Connected to Server");
    }

    @Override public void onMessage(@NonNull WebSocket ws, @NonNull String text) {
        MessageHandler.onMessage(text);
    }

    // The backend is closing the chat socket (its code says why; 1000 is a normal close)
    @Override public void onClosing(@NonNull WebSocket ws, int code, @NonNull String reason) {
        Log.i(TAG, String.format("%s Chat socket closing (code %d): %s", TAG, code, reason));
        ws.close(code, reason);
    }

    // The chat socket has closed
    @Override public void onClosed(@NonNull WebSocket ws, int code, @NonNull String reason) {
        Log.i(TAG, String.format("%s Chat socket closed (code %d): %s", TAG, code, reason));
    }

    // OnFailure, ask the ChatSocketManager to retry
    @Override public void onFailure(@NonNull WebSocket ws, @NonNull Throwable t, Response res) {
        // Tell StatusController we failed (and to cancel)
        Log.d(TAG, String.format("%s Connection failed: %s", TAG, t.getMessage()));
        ChatSocketManager.triggerRetry(retriesRemaining);
    }

}
