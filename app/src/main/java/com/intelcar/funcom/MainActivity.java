package com.intelcar.funcom;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final int REQUEST_CAPTURE = 4010;
    private static final int REQUEST_PERMISSIONS = 4011;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView statusView;
    private boolean statusReceiverRegistered;

    private final BroadcastReceiver statusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || !CommunicationService.ACTION_STATUS.equals(intent.getAction())) return;
            boolean capture = intent.getBooleanExtra("captureActive", false);
            boolean audio = intent.getBooleanExtra("audioActive", false);
            long frames = intent.getLongExtra("frames", 0L);
            long ocr = intent.getLongExtra("ocr", 0L);
            long audioChunks = intent.getLongExtra("audioChunks", 0L);
            String text = intent.getStringExtra("lastText");
            String voice = intent.getStringExtra("lastVoice");
            String command = intent.getStringExtra("lastCommand");
            String sent = intent.getStringExtra("lastSend");
            String error = intent.getStringExtra("lastError");
            showStatus(capture, audio, frames, ocr, audioChunks, text, voice, command, sent, error);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusView = findViewById(R.id.statusView);
        Button startButton = findViewById(R.id.startButton);
        Button stopButton = findViewById(R.id.stopButton);
        Button testButton = findViewById(R.id.testButton);

        startButton.setOnClickListener(v -> startCommunication());
        stopButton.setOnClickListener(v -> stopCommunication());
        testButton.setOnClickListener(v -> {
            boolean sent = FunGpsSender.send(this, "FUNGPS|DESTINO|Leiria");
            Toast.makeText(this,
                    sent ? "Teste enviado diretamente à FunGPS" : "Teste inválido",
                    Toast.LENGTH_LONG).show();
        });

        showStatus(false, false, 0, 0, 0,
                "", "", "", "Ainda sem envio", "");
    }

    @Override
    protected void onStart() {
        super.onStart();
        registerStatusReceiver();
    }

    @Override
    protected void onStop() {
        if (statusReceiverRegistered) {
            unregisterReceiver(statusReceiver);
            statusReceiverRegistered = false;
        }
        super.onStop();
    }

    private void registerStatusReceiver() {
        if (statusReceiverRegistered) return;
        IntentFilter filter = new IntentFilter(CommunicationService.ACTION_STATUS);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(statusReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(statusReceiver, filter);
        }
        statusReceiverRegistered = true;
    }

    private void startCommunication() {
        if (!hasRequiredPermissions()) {
            requestRequiredPermissions();
            return;
        }
        requestScreenCapture();
    }

    private boolean hasRequiredPermissions() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestRequiredPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(new String[]{
                    Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.POST_NOTIFICATIONS
            }, REQUEST_PERMISSIONS);
        } else {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_PERMISSIONS);
        }
    }

    private void requestScreenCapture() {
        MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
        if (manager == null) {
            Toast.makeText(this, "MediaProjection indisponível", Toast.LENGTH_LONG).show();
            return;
        }
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CAPTURE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_PERMISSIONS) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this,
                    "Sem microfone: o canal de áudio fica desligado. A escrita por OCR continua possível.",
                    Toast.LENGTH_LONG).show();
        }
        requestScreenCapture();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_CAPTURE) return;
        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(this, "Partilha cancelada", Toast.LENGTH_LONG).show();
            return;
        }

        Intent service = new Intent(this, CommunicationService.class)
                .setAction(CommunicationService.ACTION_START)
                .putExtra(CommunicationService.EXTRA_RESULT_CODE, resultCode)
                .putExtra(CommunicationService.EXTRA_RESULT_DATA, new Intent(data));
        startForegroundService(service);

        handler.postDelayed(this::openChatGpt, 900L);
    }

    private void openChatGpt() {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.openai.chatgpt");
            if (launch == null) {
                Toast.makeText(this,
                        "ChatGPT não encontrado. Abre-o manualmente; a FunCom continua ativa.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } catch (RuntimeException error) {
            Toast.makeText(this,
                    "Não foi possível abrir o ChatGPT: " + error.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void stopCommunication() {
        Intent stop = new Intent(this, CommunicationService.class)
                .setAction(CommunicationService.ACTION_STOP);
        startService(stop);
        Toast.makeText(this, "FunCom parada", Toast.LENGTH_SHORT).show();
    }

    private void showStatus(boolean capture,
                            boolean audio,
                            long frames,
                            long ocr,
                            long audioChunks,
                            String text,
                            String voice,
                            String command,
                            String sent,
                            String error) {
        String status = "CAPTURA DE ECRÃ: " + (capture ? "ATIVA" : "INATIVA")
                + "\nÁUDIO INTERNO: " + (audio ? "ATIVO" : "INATIVO / À ESPERA")
                + "\nIMAGENS RECEBIDAS: " + frames
                + "\nLEITURAS OCR: " + ocr
                + "\nBLOCOS DE ÁUDIO: " + audioChunks
                + "\n\nÚLTIMO TEXTO OCR:\n" + value(text)
                + "\n\nÚLTIMA VOZ VOSK:\n" + value(voice)
                + "\n\nÚLTIMO COMANDO:\n" + value(command)
                + "\n\nENVIO À FUNGPS:\n" + value(sent)
                + "\n\nERRO:\n" + value(error);
        statusView.setText(status);
    }

    private static String value(String value) {
        return value == null || value.trim().isEmpty() ? "—" : value.trim();
    }
}
