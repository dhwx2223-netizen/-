package com.tongtong.stargame;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import androidx.annotation.Nullable;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.util.concurrent.TimeUnit;

public class ScreenShareService extends Service {
    public static final String ACTION_START = "com.tongtong.stargame.START_SHARE";
    public static final String ACTION_STOP = "com.tongtong.stargame.STOP_SHARE";
    public static final String EXTRA_RESULT_CODE = "result_code";
    public static final String EXTRA_RESULT_DATA = "result_data";
    public static final String EXTRA_SERVER_URL = "server_url";

    private static final String CHANNEL_ID = "tongtong_screen_share";
    private static final int NOTIFICATION_ID = 7402;
    private static final int MAX_FRAME_BYTES = 850 * 1024;
    private static final long FRAME_INTERVAL_MS = 220L;

    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build();

    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread captureThread;
    private Handler captureHandler;
    private WebSocket webSocket;
    private String serverUrl;
    private boolean stopping = false;
    private long lastFrameAt = 0L;

    private final MediaProjection.Callback projectionCallback = new MediaProjection.Callback() {
        @Override
        public void onStop() {
            stopCapture("Android 시스템에서 화면 공유가 종료되었습니다.");
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopCapture("화면 공유가 중지되었습니다.");
            return START_NOT_STICKY;
        }
        if (!ACTION_START.equals(intent.getAction())) return START_NOT_STICKY;

        try {
            // Android 14+ requires the user-approved projection flow before this foreground service.
            Notification notification = buildNotification("화면 공유를 준비하고 있습니다.");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }

            int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
            Intent resultData;
            if (Build.VERSION.SDK_INT >= 33) {
                resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent.class);
            } else {
                //noinspection deprecation
                resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA);
            }
            serverUrl = intent.getStringExtra(EXTRA_SERVER_URL);
            if (resultCode != android.app.Activity.RESULT_OK || resultData == null || serverUrl == null) {
                stopCapture("화면 공유 정보를 받지 못했습니다.");
                return START_NOT_STICKY;
            }

            MediaProjectionManager manager =
                    (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            projection = manager.getMediaProjection(resultCode, resultData);
            if (projection == null) {
                stopCapture("Android 화면 공유를 시작하지 못했습니다.");
                return START_NOT_STICKY;
            }

            captureThread = new HandlerThread("TongTongScreenCapture");
            captureThread.start();
            captureHandler = new Handler(captureThread.getLooper());
            projection.registerCallback(projectionCallback, captureHandler);

            DisplayMetrics metrics = new DisplayMetrics();
            WindowManager windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
            windowManager.getDefaultDisplay().getRealMetrics(metrics);
            int width = metrics.widthPixels;
            int height = metrics.heightPixels;
            int density = metrics.densityDpi;

            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
            imageReader.setOnImageAvailableListener(this::onImageAvailable, captureHandler);

            virtualDisplay = projection.createVirtualDisplay(
                    "TongTongStarGameScreenShare",
                    width,
                    height,
                    density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    imageReader.getSurface(),
                    null,
                    captureHandler
            );

            getSharedPreferences("share_state", MODE_PRIVATE)
                    .edit().putBoolean("sharing_active", true).apply();
            updateNotification("화면 공유 중 · 알림에서 언제든 중지할 수 있습니다.");
            createRelaySession();
        } catch (SecurityException e) {
            stopCapture("Android가 화면 공유를 거부했습니다. 다시 허용한 뒤 시도해 주세요.");
        } catch (Exception e) {
            stopCapture("화면 공유 오류: " + e.getMessage());
        }
        return START_NOT_STICKY;
    }

    private void createRelaySession() {
        try {
            JSONObject payload = new JSONObject();
            payload.put("deviceName", "");
            RequestBody body = RequestBody.create(
                    MediaType.parse("application/json; charset=utf-8"),
                    payload.toString()
            );
            Request request = new Request.Builder()
                    .url(serverUrl + "/api/create")
                    .post(body)
                    .build();

            client.newCall(request).enqueue(new okhttp3.Callback() {
                @Override
                public void onFailure(okhttp3.Call call, java.io.IOException e) {
                    stopCapture("중계 서버에 연결하지 못했습니다: " + e.getMessage());
                }

                @Override
                public void onResponse(okhttp3.Call call, Response response) {
                    try (Response closeable = response) {
                        if (!closeable.isSuccessful() || closeable.body() == null) {
                            stopCapture("중계 서버가 공유 세션 생성을 거절했습니다.");
                            return;
                        }
                        JSONObject json = new JSONObject(closeable.body().string());
                        String code = json.getString("code");
                        String token = json.getString("senderToken");
                        connectWebSocket(code, token);
                    } catch (Exception e) {
                        stopCapture("중계 서버 응답을 읽지 못했습니다: " + e.getMessage());
                    }
                }
            });
        } catch (Exception e) {
            stopCapture("중계 서버 요청을 만들지 못했습니다: " + e.getMessage());
        }
    }

    private void connectWebSocket(String code, String token) throws Exception {
        String wsBase = serverUrl.startsWith("https://")
                ? "wss://" + serverUrl.substring("https://".length())
                : "ws://" + serverUrl.substring("http://".length());
        String url = wsBase + "/ws?role=sender&code=" +
                URLEncoder.encode(code, "UTF-8") + "&token=" +
                URLEncoder.encode(token, "UTF-8");

        Request request = new Request.Builder().url(url).build();
        webSocket = client.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(WebSocket webSocket, Response response) {
                updateNotification("화면 공유 연결됨 · 현재 화면이 전송 중입니다.");
            }

            @Override
            public void onMessage(WebSocket webSocket, String text) {
                if (text.contains("session-ended")) {
                    stopCapture("화면 공유 세션이 종료되었습니다.");
                }
            }

            @Override
            public void onFailure(WebSocket webSocket, Throwable t, Response response) {
                stopCapture("화면 전송 연결이 끊겼습니다: " + t.getMessage());
            }
        });
    }

    private void onImageAvailable(ImageReader reader) {
        Image image = null;
        Bitmap padded = null;
        Bitmap frame = null;
        Bitmap scaled = null;
        try {
            image = reader.acquireLatestImage();
            if (image == null || webSocket == null) return;
            long now = System.currentTimeMillis();
            if (now - lastFrameAt < FRAME_INTERVAL_MS) return;
            if (webSocket.queueSize() > 1_500_000L) return;

            Image.Plane plane = image.getPlanes()[0];
            int width = image.getWidth();
            int height = image.getHeight();
            int pixelStride = plane.getPixelStride();
            int rowPadding = plane.getRowStride() - pixelStride * width;
            int paddedWidth = width + Math.max(0, rowPadding / pixelStride);

            padded = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888);
            ByteBuffer buffer = plane.getBuffer();
            padded.copyPixelsFromBuffer(buffer);
            frame = Bitmap.createBitmap(padded, 0, 0, width, height);
            padded.recycle();
            padded = null;

            Bitmap toSend = frame;
            if (frame.getWidth() > 640) {
                int scaledHeight = Math.max(1, frame.getHeight() * 640 / frame.getWidth());
                scaled = Bitmap.createScaledBitmap(frame, 640, scaledHeight, true);
                toSend = scaled;
            }

            ByteArrayOutputStream output = new ByteArrayOutputStream();
            toSend.compress(Bitmap.CompressFormat.JPEG, 42, output);
            byte[] jpeg = output.toByteArray();
            if (jpeg.length <= MAX_FRAME_BYTES && webSocket != null) {
                if (webSocket.send(ByteString.of(jpeg))) lastFrameAt = now;
            }
        } catch (Exception ignored) {
            // A dropped frame is safer than interrupting the whole sharing session.
        } finally {
            if (image != null) image.close();
            if (scaled != null && !scaled.isRecycled()) scaled.recycle();
            if (frame != null && !frame.isRecycled()) frame.recycle();
            if (padded != null && !padded.isRecycled()) padded.recycle();
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "통통 별게임 화면 공유", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("화면 공유가 실행 중임을 표시하고 중지할 수 있습니다.");
            channel.setShowBadge(false);
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String message) {
        Intent stopIntent = new Intent(this, ScreenShareService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(
                this, 7403, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            //noinspection deprecation
            builder = new Notification.Builder(this);
        }
        builder.setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("통통 별게임 · 화면 공유 중")
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "공유 중지", stopPending);
        return builder.build();
    }

    private void updateNotification(String message) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        manager.notify(NOTIFICATION_ID, buildNotification(message));
    }

    private void stopCapture(String message) {
        if (stopping) return;
        stopping = true;
        getSharedPreferences("share_state", MODE_PRIVATE)
                .edit().putBoolean("sharing_active", false).apply();

        if (webSocket != null) {
            try { webSocket.close(1000, "Sharing stopped"); } catch (Exception ignored) {}
            webSocket = null;
        }
        if (virtualDisplay != null) {
            try { virtualDisplay.release(); } catch (Exception ignored) {}
            virtualDisplay = null;
        }
        if (imageReader != null) {
            try { imageReader.setOnImageAvailableListener(null, null); imageReader.close(); }
            catch (Exception ignored) {}
            imageReader = null;
        }
        if (projection != null) {
            try { projection.unregisterCallback(projectionCallback); } catch (Exception ignored) {}
            try { projection.stop(); } catch (Exception ignored) {}
            projection = null;
        }
        if (captureThread != null) {
            try { captureThread.quitSafely(); } catch (Exception ignored) {}
            captureThread = null;
            captureHandler = null;
        }
        try { client.dispatcher().cancelAll(); } catch (Exception ignored) {}
        try { stopForeground(STOP_FOREGROUND_REMOVE); } catch (Exception ignored) {}
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (!stopping) stopCapture("화면 공유가 종료되었습니다.");
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
