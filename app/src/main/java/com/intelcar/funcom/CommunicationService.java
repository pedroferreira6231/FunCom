package com.intelcar.funcom;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;

import com.google.android.gms.tasks.Task;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.StorageService;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * APP intermédia real entre ChatGPT e FunGPS.
 * Canal escrito: MediaProjection -> ImageReader -> OCR -> FUNGPS|... -> broadcast explícito.
 * Canal áudio: AudioPlaybackCapture -> Vosk inglês -> FUNGPS|... -> broadcast explícito.
 * Não declara nem usa AccessibilityService.
 */
public final class CommunicationService extends Service {
    public static final String ACTION_START = "com.intelcar.funcom.START";
    public static final String ACTION_STOP = "com.intelcar.funcom.STOP";
    public static final String ACTION_STATUS = "com.intelcar.funcom.STATUS";
    public static final String EXTRA_RESULT_CODE = "resultCode";
    public static final String EXTRA_RESULT_DATA = "resultData";

    private static final int NOTIFICATION_ID = 701;
    private static final String CHANNEL_ID = "funcom_bridge";
    private static final int AUDIO_SAMPLE_RATE = 16000;
    private static final long OCR_INTERVAL_MS = 650L;
    private static final long COMMAND_DEDUPE_MS = 3500L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread imageThread;
    private Handler imageHandler;
    private TextRecognizer textRecognizer;
    private final AtomicBoolean ocrBusy = new AtomicBoolean(false);
    private long lastOcrAt;

    private Model voskModel;
    private boolean voskModelLoading;
    private AudioRecord audioRecord;
    private Recognizer recognizer;
    private Thread audioThread;
    private volatile boolean audioRunning;

    private boolean captureActive;
    private boolean audioActive;
    private long frameCount;
    private long ocrCount;
    private long audioChunkCount;
    private String lastText = "";
    private String lastVoice = "";
    private String lastCommand = "";
    private String lastSend = "Ainda sem envio";
    private String lastError = "";
    private long lastCommandAt;

    private final MediaProjection.Callback projectionCallback = new MediaProjection.Callback() {
        @Override
        public void onStop() {
            mainHandler.post(() -> {
                lastError = "A autorização de partilha terminou";
                releaseCapture(false);
                publishStatus();
            });
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        prepareVoskModel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!ACTION_START.equals(action)) return START_NOT_STICKY;

        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED);
        Intent resultData;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent.class);
        } else {
            //noinspection deprecation
            resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA);
        }

        int foregroundTypes = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            foregroundTypes |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        }
        ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification("A iniciar comunicação"),
                foregroundTypes
        );

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            lastError = "Partilha não autorizada";
            publishStatus();
            return START_NOT_STICKY;
        }

        configureProjection(resultCode, resultData);
        return START_STICKY;
    }

    private void configureProjection(int resultCode, Intent resultData) {
        releaseCapture(true);
        try {
            MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
            if (manager == null) throw new IllegalStateException("MediaProjectionManager indisponível");
            projection = manager.getMediaProjection(resultCode, resultData);
            if (projection == null) throw new IllegalStateException("MediaProjection nula");
            projection.registerCallback(projectionCallback, mainHandler);
            startScreenCapture();
            startAudioCaptureWhenReady();
            lastError = "";
            publishStatus();
        } catch (RuntimeException error) {
            lastError = "Falha ao iniciar partilha: " + safe(error);
            publishStatus();
        }
    }

    private void startScreenCapture() {
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        int width = Math.max(1, metrics.widthPixels);
        int height = Math.max(1, metrics.heightPixels);
        int density = Math.max(1, metrics.densityDpi);

        imageThread = new HandlerThread("FunCom-OCR");
        imageThread.start();
        imageHandler = new Handler(imageThread.getLooper());
        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        imageReader.setOnImageAvailableListener(this::onImageAvailable, imageHandler);
        virtualDisplay = projection.createVirtualDisplay(
                "FunCom-ChatGPT",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.getSurface(),
                null,
                imageHandler
        );
        captureActive = virtualDisplay != null;
        updateNotification();
    }

    private void onImageAvailable(ImageReader reader) {
        Image image = null;
        try {
            image = reader.acquireLatestImage();
            if (image == null) return;
            frameCount++;
            long now = System.currentTimeMillis();
            if (now - lastOcrAt < OCR_INTERVAL_MS || !ocrBusy.compareAndSet(false, true)) {
                publishStatus();
                return;
            }
            lastOcrAt = now;
            Bitmap bitmap = imageToBitmap(image);
            if (bitmap == null) {
                ocrBusy.set(false);
                return;
            }
            Task<Text> task = textRecognizer.process(InputImage.fromBitmap(bitmap, 0));
            task.addOnSuccessListener(result -> {
                ocrCount++;
                lastText = truncate(result.getText(), 280);
                List<String> commands = WrittenCommandParser.findCommands(result.getText());
                for (String command : commands) deliverCommand(command, "OCR");
                publishStatus();
            }).addOnFailureListener(error -> {
                lastError = "OCR: " + safe(error);
                publishStatus();
            }).addOnCompleteListener(done -> {
                bitmap.recycle();
                ocrBusy.set(false);
            });
        } catch (RuntimeException error) {
            lastError = "Imagem: " + safe(error);
            ocrBusy.set(false);
            publishStatus();
        } finally {
            if (image != null) image.close();
        }
    }

    private Bitmap imageToBitmap(Image image) {
        Image.Plane[] planes = image.getPlanes();
        if (planes.length == 0) return null;
        Image.Plane plane = planes[0];
        ByteBuffer buffer = plane.getBuffer();
        int pixelStride = plane.getPixelStride();
        int rowStride = plane.getRowStride();
        int width = image.getWidth();
        int height = image.getHeight();
        int rowPadding = rowStride - pixelStride * width;
        int bitmapWidth = width + Math.max(0, rowPadding / Math.max(1, pixelStride));
        Bitmap padded = Bitmap.createBitmap(bitmapWidth, height, Bitmap.Config.ARGB_8888);
        padded.copyPixelsFromBuffer(buffer);
        if (bitmapWidth == width) return padded;
        Bitmap cropped = Bitmap.createBitmap(padded, 0, 0, width, height);
        padded.recycle();
        return cropped;
    }

    private void prepareVoskModel() {
        if (voskModel != null || voskModelLoading) return;
        voskModelLoading = true;
        StorageService.unpack(
                this,
                "model-en",
                "model-en",
                model -> mainHandler.post(() -> {
                    voskModelLoading = false;
                    voskModel = model;
                    startAudioCaptureWhenReady();
                    publishStatus();
                }),
                error -> mainHandler.post(() -> {
                    voskModelLoading = false;
                    lastError = "Modelo Vosk: " + safe(error);
                    publishStatus();
                })
        );
    }

    private void startAudioCaptureWhenReady() {
        if (projection == null || voskModel == null || audioRunning) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            lastError = "Áudio sem permissão RECORD_AUDIO; OCR continua disponível";
            publishStatus();
            return;
        }
        try {
            int min = AudioRecord.getMinBufferSize(
                    AUDIO_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
            );
            int bufferSize = Math.max(min > 0 ? min * 2 : AUDIO_SAMPLE_RATE, AUDIO_SAMPLE_RATE);
            AudioPlaybackCaptureConfiguration.Builder capture =
                    new AudioPlaybackCaptureConfiguration.Builder(projection);
            try {
                int uid = getPackageManager().getApplicationInfo("com.openai.chatgpt", 0).uid;
                capture.addMatchingUid(uid);
            } catch (PackageManager.NameNotFoundException missing) {
                capture.addMatchingUsage(AudioAttributes.USAGE_MEDIA);
                capture.addMatchingUsage(AudioAttributes.USAGE_UNKNOWN);
            }

            AudioFormat format = new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(AUDIO_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .build();

            audioRecord = new AudioRecord.Builder()
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferSize)
                    .setAudioPlaybackCaptureConfig(capture.build())
                    .build();
            if (audioRecord.getState() != AudioRecord.STATE_INITIALIZED) {
                throw new IOException("AudioRecord não inicializado");
            }
            recognizer = new Recognizer(voskModel, AUDIO_SAMPLE_RATE);
            audioRecord.startRecording();
            if (audioRecord.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                throw new IOException("AudioRecord não entrou em gravação");
            }
            audioRunning = true;
            audioActive = true;
            audioThread = new Thread(() -> runAudioLoop(bufferSize), "FunCom-Audio");
            audioThread.start();
            updateNotification();
            publishStatus();
        } catch (IOException | RuntimeException error) {
            lastError = "Áudio interno indisponível: " + safe(error) + "; OCR continua disponível";
            releaseAudio();
            publishStatus();
        }
    }

    private void runAudioLoop(int bufferSize) {
        short[] buffer = new short[Math.max(2048, bufferSize / 2)];
        while (audioRunning && audioRecord != null && recognizer != null) {
            try {
                int read = audioRecord.read(buffer, 0, buffer.length);
                if (read <= 0) continue;
                audioChunkCount++;
                boolean finalResult = recognizer.acceptWaveForm(buffer, read);
                if (finalResult) {
                    String text = extractVoskText(recognizer.getResult());
                    if (!text.isEmpty()) {
                        lastVoice = truncate(text, 180);
                        String command = VoiceCommandParser.toWrittenCommand(text);
                        if (command != null) deliverCommand(command, "ÁUDIO");
                    }
                }
                if (audioChunkCount % 10 == 0) publishStatus();
            } catch (RuntimeException error) {
                lastError = "Loop áudio: " + safe(error);
                publishStatus();
                break;
            }
        }
        releaseAudio();
    }

    private String extractVoskText(String json) {
        try {
            return new JSONObject(json).optString("text", "").trim();
        } catch (RuntimeException error) {
            return "";
        }
    }

    private synchronized void deliverCommand(String command, String source) {
        String canonical = WrittenCommandParser.canonicalize(command);
        if (canonical == null) return;
        long now = System.currentTimeMillis();
        if (canonical.equals(lastCommand) && now - lastCommandAt < COMMAND_DEDUPE_MS) return;
        lastCommand = canonical;
        lastCommandAt = now;
        boolean sent = FunGpsSender.send(this, canonical);
        lastSend = (sent ? "ENVIADO" : "FALHOU") + " por " + source + ": " + canonical;
        publishStatus();
    }

    private void publishStatus() {
        Intent status = new Intent(ACTION_STATUS)
                .setPackage(getPackageName())
                .putExtra("captureActive", captureActive)
                .putExtra("audioActive", audioActive)
                .putExtra("frames", frameCount)
                .putExtra("ocr", ocrCount)
                .putExtra("audioChunks", audioChunkCount)
                .putExtra("lastText", lastText)
                .putExtra("lastVoice", lastVoice)
                .putExtra("lastCommand", lastCommand)
                .putExtra("lastSend", lastSend)
                .putExtra("lastError", lastError);
        sendBroadcast(status);
    }

    private Notification buildNotification(String detail) {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("FunCom — comunicação ativa")
                .setContentText(detail)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    private void updateNotification() {
        String detail = "OCR " + (captureActive ? "ativo" : "inativo")
                + " · áudio " + (audioActive ? "ativo" : "indisponível/à espera");
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification(detail));
    }

    private void createNotificationChannel() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "FunCom comunicação",
                NotificationManager.IMPORTANCE_LOW
        );
        manager.createNotificationChannel(channel);
    }

    private void releaseAudio() {
        audioRunning = false;
        audioActive = false;
        AudioRecord record = audioRecord;
        audioRecord = null;
        if (record != null) {
            try { record.stop(); } catch (RuntimeException ignored) { }
            record.release();
        }
        Recognizer oldRecognizer = recognizer;
        recognizer = null;
        if (oldRecognizer != null) oldRecognizer.close();
        audioThread = null;
    }

    private void releaseCapture(boolean keepProjectionCallbackSafe) {
        releaseAudio();
        captureActive = false;
        if (virtualDisplay != null) virtualDisplay.release();
        virtualDisplay = null;
        if (imageReader != null) imageReader.close();
        imageReader = null;
        if (imageThread != null) imageThread.quitSafely();
        imageThread = null;
        imageHandler = null;
        if (projection != null) {
            try { projection.unregisterCallback(projectionCallback); } catch (RuntimeException ignored) { }
            if (!keepProjectionCallbackSafe) {
                try { projection.stop(); } catch (RuntimeException ignored) { }
            }
        }
        projection = null;
    }

    @Override
    public void onDestroy() {
        releaseCapture(false);
        if (textRecognizer != null) textRecognizer.close();
        if (voskModel != null) voskModel.close();
        voskModel = null;
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private static String safe(Throwable error) {
        if (error == null) return "erro desconhecido";
        String message = error.getMessage();
        return message == null || message.trim().isEmpty()
                ? error.getClass().getSimpleName()
                : message.trim();
    }

    private static String truncate(String value, int max) {
        if (value == null) return "";
        String clean = value.replace('\r', ' ').replace('\n', ' ').replaceAll("\\s+", " ").trim();
        return clean.length() <= max ? clean : clean.substring(0, max) + "…";
    }
}
