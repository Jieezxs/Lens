package com.example.lens;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.MeteringPointFactory;
import androidx.camera.core.Preview;
import androidx.camera.core.resolutionselector.AspectRatioStrategy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.concurrent.ExecutionException;

public class MainActivity extends AppCompatActivity {

    private static final int CAMERA_PERMISSION_CODE = 100;

    private TextRecognitionManager textRecognitionManager;
    private TranslationManager translationManager;
    private FirestoreManager firestoreManager;

    private String currentDocumentId = null;
    private String originalText = "";
    private String sourceLanguageCode = "";
    private boolean isFrozen = false;
    private boolean isReadyToProceed = false;
    private Bitmap frozenBitmap = null;

    private View cameraPovContainer;
    private ScrollView translationPanel;
    private View cardPanelPhotoThumb;
    private ImageView ivPanelPhotoThumb;
    private View photoInspectOverlay;
    private ImageView ivZoomedPhoto;

    private PreviewView previewView;
    private ImageView ivFrozenPreview;
    private ScannerOverlayView scannerOverlay;
    private TextView cameraStatus;
    private EditText detectedText;
    private TextView detectedLanguage;
    private TextView translatedText;
    private TextView translationStatus;

    private Button btnScanText;
    private Button btnTranslate;
    private Button btnClear;

    private Spinner sourceLanguage;
    private Spinner targetLanguage;

    private ProcessCameraProvider cameraProvider;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        textRecognitionManager = new TextRecognitionManager();
        translationManager = new TranslationManager();
        firestoreManager = new FirestoreManager();

        initViews();
        setupSpinners();
        setupClickListeners();
        setupBackNavigation();

        if (checkCameraPermission()) {
            startCamera();
        } else {
            requestCameraPermission();
        }
    }

    private void initViews() {
        cameraPovContainer = findViewById(R.id.cameraPovContainer);
        translationPanel = findViewById(R.id.translationPanel);
        cardPanelPhotoThumb = findViewById(R.id.cardPanelPhotoThumb);
        ivPanelPhotoThumb = findViewById(R.id.ivPanelPhotoThumb);
        photoInspectOverlay = findViewById(R.id.photoInspectOverlay);
        ivZoomedPhoto = findViewById(R.id.ivZoomedPhoto);

        previewView = findViewById(R.id.previewView);
        ivFrozenPreview = findViewById(R.id.ivFrozenPreview);
        scannerOverlay = findViewById(R.id.scannerOverlay);
        cameraStatus = findViewById(R.id.cameraStatus);
        detectedText = findViewById(R.id.detectedText);
        detectedLanguage = findViewById(R.id.detectedLanguage);
        translatedText = findViewById(R.id.translatedText);
        translationStatus = findViewById(R.id.translationStatus);

        btnScanText = findViewById(R.id.btnScanText);
        btnTranslate = findViewById(R.id.btnTranslate);
        btnClear = findViewById(R.id.btnClear);
        Button btnBackHome = findViewById(R.id.btnBackHome);
        Button btnHistory = findViewById(R.id.btnHistory);
        Button btnBackToCamera = findViewById(R.id.btnBackToCamera);

        sourceLanguage = findViewById(R.id.sourceLanguage);
        targetLanguage = findViewById(R.id.targetLanguage);

        if (scannerOverlay != null) {
            scannerOverlay.bringToFront();
        }

        if (btnBackHome != null) {
            btnBackHome.setOnClickListener(v -> goBackToHome());
        }
        if (btnBackToCamera != null) {
            btnBackToCamera.setOnClickListener(v -> clearResults());
        }
        if (btnHistory != null) {
            btnHistory.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, HistoryActivity.class);
                startActivity(intent);
            });
        }
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (photoInspectOverlay != null && photoInspectOverlay.getVisibility() == View.VISIBLE) {
                    closeFocusedPhoto();
                } else if (translationPanel != null && translationPanel.getVisibility() == View.VISIBLE) {
                    clearResults();
                } else {
                    goBackToHome();
                }
            }
        });
    }

    private void goBackToHome() {
        Intent intent = new Intent(MainActivity.this, HomeActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    private void setupSpinners() {
        ArrayAdapter<String> sourceAdapter = new ArrayAdapter<String>(
                this,
                android.R.layout.simple_spinner_item,
                translationManager.getSourceLanguageNames()
        ) {
            @NonNull
            @Override
            public View getView(int position, View convertView, @NonNull ViewGroup parent) {
                View view = super.getView(position, convertView, parent);
                if (view instanceof TextView) {
                    ((TextView) view).setTextColor(Color.parseColor("#F1F5F9"));
                }
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, @NonNull ViewGroup parent) {
                View view = super.getDropDownView(position, convertView, parent);
                view.setBackgroundColor(Color.parseColor("#121E33"));
                if (view instanceof TextView) {
                    ((TextView) view).setTextColor(Color.parseColor("#F1F5F9"));
                }
                return view;
            }
        };
        sourceAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sourceLanguage.setAdapter(sourceAdapter);

        ArrayAdapter<String> targetAdapter = new ArrayAdapter<String>(
                this,
                android.R.layout.simple_spinner_item,
                translationManager.getTargetLanguageNames()
        ) {
            @NonNull
            @Override
            public View getView(int position, View convertView, @NonNull ViewGroup parent) {
                View view = super.getView(position, convertView, parent);
                if (view instanceof TextView) {
                    ((TextView) view).setTextColor(Color.parseColor("#F1F5F9"));
                }
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, @NonNull ViewGroup parent) {
                View view = super.getDropDownView(position, convertView, parent);
                view.setBackgroundColor(Color.parseColor("#121E33"));
                if (view instanceof TextView) {
                    ((TextView) view).setTextColor(Color.parseColor("#F1F5F9"));
                }
                return view;
            }
        };
        targetAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        targetLanguage.setAdapter(targetAdapter);
    }

    private void setupClickListeners() {
        btnScanText.setOnClickListener(v -> {
            if (!isFrozen) {
                capturePhotoForCheck();
            } else if (isReadyToProceed) {
                proceedToTranslate();
            }
        });

        btnTranslate.setOnClickListener(v -> translateText());
        btnClear.setOnClickListener(v -> clearResults());
        btnTranslate.setEnabled(false);

        if (cardPanelPhotoThumb != null) {
            cardPanelPhotoThumb.setOnClickListener(v -> openFocusedPhoto());
        }
        if (photoInspectOverlay != null) {
            photoInspectOverlay.setOnClickListener(v -> closeFocusedPhoto());
        }
    }

    private boolean checkCameraPermission() {
        return ContextCompat.checkSelfPermission(
                this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestCameraPermission() {
        ActivityCompat.requestPermissions(
                this,
                new String[]{Manifest.permission.CAMERA},
                CAMERA_PERMISSION_CODE
        );
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);

        future.addListener(() -> {
            if (isFinishing() || isDestroyed()) return;
            try {
                cameraProvider = future.get();
                bindPreview(cameraProvider);
            } catch (ExecutionException | InterruptedException e) {
                cameraStatus.setText("ERROR STARTING CAMERA");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @SuppressLint("ClickableViewAccessibility")
    private void bindPreview(@NonNull ProcessCameraProvider provider) {
        provider.unbindAll();

        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);

        ResolutionSelector resolutionSelector = new ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .build();

        Preview preview = new Preview.Builder()
                .setResolutionSelector(resolutionSelector)
                .build();

        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        CameraSelector selector = CameraSelector.DEFAULT_BACK_CAMERA;
        Camera camera = provider.bindToLifecycle(this, selector, preview);

        cameraStatus.setText("CAMERA READY (TAP SCREEN TO FOCUS)");

        View.OnTouchListener focusListener = (v, event) -> {
            if (!isFrozen && event.getAction() == MotionEvent.ACTION_UP) {
                MeteringPointFactory factory = previewView.getMeteringPointFactory();
                MeteringPoint point = factory.createPoint(event.getX(), event.getY());
                FocusMeteringAction action = new FocusMeteringAction.Builder(point).build();
                camera.getCameraControl().startFocusAndMetering(action);
                cameraStatus.setText("FOCUSING CAMERA...");
                v.performClick();
            }
            return true;
        };

        previewView.setOnTouchListener(focusListener);

        if (scannerOverlay != null) {
            scannerOverlay.setOnOutsideTapListener((x, y) -> {
                if (!isFrozen) {
                    MeteringPointFactory factory = previewView.getMeteringPointFactory();
                    MeteringPoint point = factory.createPoint(x, y);
                    FocusMeteringAction action = new FocusMeteringAction.Builder(point).build();
                    camera.getCameraControl().startFocusAndMetering(action);
                    cameraStatus.setText("FOCUSING CAMERA...");
                }
            });
        }
    }

    private void capturePhotoForCheck() {
        Bitmap rawBitmap = previewView.getBitmap();

        if (rawBitmap == null) {
            Toast.makeText(this, "Camera is not ready yet", Toast.LENGTH_SHORT).show();
            return;
        }

        frozenBitmap = rawBitmap;
        showFrozenImage();
        isFrozen = true;
        isReadyToProceed = true;

        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }

        btnScanText.setText("✓ CHECK");
        btnScanText.setEnabled(true);
        cameraStatus.setText("PHOTO CAPTURED - TAP CHECK TO PROCEED OR X TO RETAKE");
    }

    private void showFrozenImage() {
        if (frozenBitmap == null || ivFrozenPreview == null) return;
        ivFrozenPreview.setPivotX(0f);
        ivFrozenPreview.setPivotY(0f);
        ivFrozenPreview.setScaleX(1.0f);
        ivFrozenPreview.setScaleY(1.0f);
        ivFrozenPreview.setImageBitmap(frozenBitmap);
        ivFrozenPreview.setVisibility(View.VISIBLE);
    }

    private Bitmap toUprightBitmap(Bitmap source, float degrees) {
        if (source == null || degrees == 0f) return source;
        Matrix matrix = new Matrix();
        matrix.postRotate(degrees);
        return Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
    }

    private void proceedToTranslate() {
        if (frozenBitmap == null) {
            Toast.makeText(this, "No captured photo found.", Toast.LENGTH_SHORT).show();
            return;
        }

        isReadyToProceed = false;

        Bitmap workingBitmap = frozenBitmap;
        if (workingBitmap.getWidth() > workingBitmap.getHeight()) {
            workingBitmap = toUprightBitmap(workingBitmap, 90f);
        }

        Bitmap preparedBitmap = textRecognitionManager.prepareBitmapForOcr(workingBitmap);
        Bitmap croppedBitmap = textRecognitionManager.cropToScanBox(
                preparedBitmap,
                scannerOverlay != null ? scannerOverlay.getNormalizedScanRect() : null
        );

        if (ivPanelPhotoThumb != null) {
            ivPanelPhotoThumb.setImageBitmap(workingBitmap);
        }

        if (cameraPovContainer != null) cameraPovContainer.setVisibility(View.GONE);
        if (translationPanel != null) translationPanel.setVisibility(View.VISIBLE);

        btnScanText.setEnabled(false);
        btnScanText.setText("SCANNING...");
        cameraStatus.setText("PROCEEDING TO TRANSLATE...");
        translationStatus.setText("Recognizing text...");
        translatedText.setText("Translation will appear here.");
        btnTranslate.setEnabled(false);

        int selectedPosition = sourceLanguage.getSelectedItemPosition();

        textRecognitionManager.processImage(croppedBitmap, selectedPosition, new TextRecognitionManager.OnOcrResultListener() {
            @Override
            public void onSuccess(String recognizedText) {
                originalText = recognizedText;

                if (originalText.isEmpty()) {
                    detectedText.setText("");
                    detectedLanguage.setText("Detected Language: None");
                    finishScanning("No text found inside box. Tap BACK to retry.");
                    return;
                }

                detectedText.setText(originalText);

                if (selectedPosition == 0) {
                    translationManager.detectLanguage(originalText, (langCode, langName) -> {
                        sourceLanguageCode = langCode;
                        detectedLanguage.setText("Detected Language: " + langName);
                        saveScannedTextToFirebase(originalText, langName);

                        if ("none".equalsIgnoreCase(langCode)) {
                            btnTranslate.setEnabled(false);
                            finishScanning("Unsupported language detected. Only English, Tagalog, and Korean are supported.");
                        } else {
                            btnTranslate.setEnabled(true);
                            finishScanning("Ready. Tap TRANSLATE.");
                        }
                    });
                } else {
                    sourceLanguageCode = translationManager.getSourceLanguageCodes()[selectedPosition];
                    String selectedLangName = translationManager.getSourceLanguageNames()[selectedPosition];
                    detectedLanguage.setText("Detected Language: " + selectedLangName);

                    saveScannedTextToFirebase(originalText, selectedLangName);

                    btnTranslate.setEnabled(true);
                    finishScanning("Ready. Tap TRANSLATE.");
                }
            }

            @Override
            public void onFailure(Exception e) {
                detectedText.setText("");
                finishScanning("Text recognition failed. Tap BACK to retry.");
            }
        });
    }

    private void saveScannedTextToFirebase(String text, String sourceLang) {
        currentDocumentId = null;
        firestoreManager.saveScannedText(text, sourceLang, new FirestoreManager.OnSaveListener() {
            @Override
            public void onSuccess(String documentId) {
                currentDocumentId = documentId;
            }

            @Override
            public void onFailure(Exception e) {
            }
        });
    }

    private void translateText() {
        String textToTranslate = detectedText.getText().toString().trim();

        if (textToTranslate.isEmpty()) {
            Toast.makeText(this, "Please scan or enter text first.", Toast.LENGTH_SHORT).show();
            return;
        }

        originalText = textToTranslate;
        int sourcePosition = sourceLanguage.getSelectedItemPosition();
        int targetPosition = targetLanguage.getSelectedItemPosition();

        if (sourcePosition < 0 || targetPosition < 0) return;

        String srcCode = (sourcePosition == 0) ? sourceLanguageCode : translationManager.getSourceLanguageCodes()[sourcePosition];
        String srcName = (sourcePosition == 0) ? translationManager.languageNameFromCode(sourceLanguageCode) : translationManager.getSourceLanguageNames()[sourcePosition];
        String tgtCode = translationManager.getTargetLanguageCodes()[targetPosition];
        String tgtName = translationManager.getTargetLanguageNames()[targetPosition];

        btnTranslate.setEnabled(false);
        translationStatus.setText("Translating...");

        translationManager.translateText(textToTranslate, srcCode, tgtCode, new TranslationManager.OnTranslationListener() {
            @Override
            public void onSuccess(String resultText, String detectedSourceLangName, String detectedSourceLangCode) {
                runOnUiThread(() -> {
                    detectedLanguage.setText("Detected Language: " + (sourcePosition == 0 ? detectedSourceLangName : srcName));
                    translatedText.setText(resultText);
                    translationStatus.setText("Translation completed. Tap BACK to scan again.");
                    btnTranslate.setEnabled(true);

                    firestoreManager.updateTranslation(
                            currentDocumentId,
                            textToTranslate,
                            (sourcePosition == 0 ? detectedSourceLangName : srcName),
                            tgtName,
                            resultText,
                            new FirestoreManager.OnSaveListener() {
                                @Override
                                public void onSuccess(String documentId) {
                                    currentDocumentId = documentId;
                                }

                                @Override
                                public void onFailure(Exception e) {
                                }
                            }
                    );
                });
            }

            @Override
            public void onFailure(Exception e) {
                runOnUiThread(() -> {
                    translationStatus.setText("Translation error: " + e.getMessage());
                    btnTranslate.setEnabled(true);
                });
            }
        });
    }

    private void clearResults() {
        if (photoInspectOverlay != null && photoInspectOverlay.getVisibility() == View.VISIBLE) {
            closeFocusedPhoto();
            return;
        }

        boolean wasFrozen = isFrozen;
        isFrozen = false;
        isReadyToProceed = false;
        frozenBitmap = null;
        currentDocumentId = null;

        if (ivFrozenPreview != null) {
            ivFrozenPreview.setImageBitmap(null);
            ivFrozenPreview.setVisibility(View.INVISIBLE);
        }

        if (ivPanelPhotoThumb != null) ivPanelPhotoThumb.setImageBitmap(null);
        if (ivZoomedPhoto != null) ivZoomedPhoto.setImageBitmap(null);

        if (cameraPovContainer != null) cameraPovContainer.setVisibility(View.VISIBLE);
        if (translationPanel != null) translationPanel.setVisibility(View.GONE);

        detectedText.setText("");
        detectedLanguage.setText("Detected Language: Waiting...");
        translatedText.setText("Your translated text will appear here.");
        translationStatus.setText("Ready to scan.");

        btnTranslate.setEnabled(false);
        btnScanText.setText("PICTURE");
        btnScanText.setEnabled(true);

        if (wasFrozen) {
            startCamera();
        }
    }

    private void openFocusedPhoto() {
        if (frozenBitmap == null || photoInspectOverlay == null || ivZoomedPhoto == null) return;
        Bitmap displayBitmap = frozenBitmap.getWidth() > frozenBitmap.getHeight()
                ? toUprightBitmap(frozenBitmap, 90f)
                : frozenBitmap;
        ivZoomedPhoto.setImageBitmap(displayBitmap);
        photoInspectOverlay.setVisibility(View.VISIBLE);
    }

    private void closeFocusedPhoto() {
        if (photoInspectOverlay != null) {
            photoInspectOverlay.setVisibility(View.GONE);
        }
    }

    private void finishScanning(String message) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (isFrozen) {
                btnScanText.setEnabled(false);
                btnScanText.setText("SCANNED");
                cameraStatus.setText("IMAGE FROZEN");
            } else {
                btnScanText.setEnabled(true);
                btnScanText.setText("PICTURE");
                cameraStatus.setText("CAMERA READY (TAP SCREEN TO FOCUS)");
            }
            translationStatus.setText(message);
        });
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            @NonNull String[] permissions,
            @NonNull int[] grantResults) {

        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == CAMERA_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCamera();
            } else {
                cameraStatus.setText("CAMERA PERMISSION DENIED");
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (textRecognitionManager != null) textRecognitionManager.close();
        if (translationManager != null) translationManager.close();
    }
}