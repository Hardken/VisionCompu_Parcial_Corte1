package com.example.opencv_android;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.Spinner;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import org.opencv.android.OpenCVLoader;
import org.opencv.android.Utils;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

import java.io.IOException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private PreviewView previewView;
    private ImageView imageOverlay;
    private int lensFacing = CameraSelector.LENS_FACING_BACK;
    private ProcessCameraProvider cameraProvider;
    private ExecutorService cameraExecutor;
    private Spinner spinnerOperations;
    private Bitmap currentBitmap;
    private ActivityResultLauncher<Intent> galleryLauncher;

    private static final int PERMISSION_REQUEST_CAMERA = 1001;
    private int selectedOperation = 0; // 0 = Canny, 1 = Opening
    static {
        if (!OpenCVLoader.initDebug()) {
            Log.e("OpenCV", "No se pudo inicializar OpenCV");
        } else {
            Log.d("OpenCV", "OpenCV cargado correctamente");
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        previewView = findViewById(R.id.previewView);
        imageOverlay = findViewById(R.id.imageView);
        cameraExecutor = Executors.newSingleThreadExecutor();
        spinnerOperations = findViewById(R.id.spinnerOperations);
        Button btnGallery = findViewById(R.id.btnGallery);
        Button btnApply = findViewById(R.id.btnApply);
        String[] operations = {
                "Canny (Detección de bordes)",   // case 0
                "Escala de grises",             // case 1
                "Binarización (Umbral)",        // case 2
                "Desenfoque Gaussiano",         // case 3
                "Erosión",                      // case 4
                "Dilatación",                   // case 5
                "Apertura (Opening)",           // case 6
                "Cierre (Closing)",             // case 7
                "Gradiente Morfológico",        // case 8
                "Top-hat",                      // case 9
                "Black-hat",                    // case 10
                "Color Pop (Rojo)",     // case 11
                "Color Pop (Verde)",    // case 12
                "Color Pop (Azul)"      // case 13
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, operations);
        spinnerOperations.setAdapter(adapter);
        spinnerOperations.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
                selectedOperation = position; // actualizar la operación seleccionada
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
                selectedOperation = -1; // Ninguna
            }
        });

        // Lanzador para la galería
        galleryLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK) {
                        Intent data = result.getData();
                        if (data != null) {
                            Uri selectedImageUri = data.getData();
                            try {
                                currentBitmap = MediaStore.Images.Media.getBitmap(getContentResolver(), selectedImageUri);

                                // Mostrar imagen en el overlay
                                imageOverlay.setVisibility(View.VISIBLE);
                                imageOverlay.setImageBitmap(currentBitmap);

                                // Si quieres ocultar la cámara:
                                previewView.setVisibility(View.GONE);

                            } catch (IOException e) {
                                e.printStackTrace();
                            }
                        }
                    }
                });
        btnGallery.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            galleryLauncher.launch(intent);
        });

        btnApply.setOnClickListener(v -> {
            if (currentBitmap != null) {
                applyMorphologicalOperation();
            }
        });
        findViewById(R.id.btnSwitchCamera).setOnClickListener(v -> switchCamera());
        // permisos de cámara
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA}, PERMISSION_REQUEST_CAMERA);
        } else {
            startCamera();
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture =
                ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                cameraProvider = cameraProviderFuture.get();
                cameraProvider.unbindAll();

                CameraSelector cameraSelector = new CameraSelector.Builder()
                        .requireLensFacing(lensFacing)
                        .build();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                // análisis de imagen
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();

                analysis.setAnalyzer(cameraExecutor, this::processImage);

                cameraProvider.bindToLifecycle(this, cameraSelector, preview, analysis);

            } catch (ExecutionException | InterruptedException e) {
                e.printStackTrace();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private Mat applyOperation(Mat srcIn, int operation) {
        // 1) Normalizar a RGB (3 canales)
        Mat srcRGB = new Mat();
        if (srcIn.channels() == 4) {
            Imgproc.cvtColor(srcIn, srcRGB, Imgproc.COLOR_RGBA2RGB);
        } else if (srcIn.channels() == 1) {
            Imgproc.cvtColor(srcIn, srcRGB, Imgproc.COLOR_GRAY2RGB);
        } else {
            srcRGB = srcIn.clone();
        }

        Mat dst = new Mat();
        Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, new Size(5, 5));

        switch (operation) {
            case 0: { // Canny
                Mat gray = new Mat();
                Imgproc.cvtColor(srcRGB, gray, Imgproc.COLOR_RGB2GRAY);
                Imgproc.Canny(gray, dst, 100, 200);
                gray.release();
                break;
            }
            case 1: // Escala de grises
                Imgproc.cvtColor(srcRGB, dst, Imgproc.COLOR_RGB2GRAY);
                break;

            case 2: { // Binarización
                Mat gray = new Mat();
                Imgproc.cvtColor(srcRGB, gray, Imgproc.COLOR_RGB2GRAY);
                Imgproc.threshold(gray, dst, 128, 255, Imgproc.THRESH_BINARY);
                gray.release();
                break;
            }
            case 3: // Desenfoque Gaussiano
                Imgproc.GaussianBlur(srcRGB, dst, new Size(9, 9), 0);
                break;

            case 4: { // Erosión
                Mat gray = new Mat();
                Imgproc.cvtColor(srcRGB, gray, Imgproc.COLOR_RGB2GRAY);
                Imgproc.erode(gray, dst, kernel);
                gray.release();
                break;
            }
            case 5: { // Dilatación
                Mat gray = new Mat();
                Imgproc.cvtColor(srcRGB, gray, Imgproc.COLOR_RGB2GRAY);
                Imgproc.dilate(gray, dst, kernel);
                gray.release();
                break;
            }
            case 6: { // Apertura
                Mat gray = new Mat();
                Imgproc.cvtColor(srcRGB, gray, Imgproc.COLOR_RGB2GRAY);
                Imgproc.morphologyEx(gray, dst, Imgproc.MORPH_OPEN, kernel);
                gray.release();
                break;
            }
            case 7: { // Cierre
                Mat gray = new Mat();
                Imgproc.cvtColor(srcRGB, gray, Imgproc.COLOR_RGB2GRAY);
                Imgproc.morphologyEx(gray, dst, Imgproc.MORPH_CLOSE, kernel);
                gray.release();
                break;
            }
            case 8: { // Gradiente
                Mat gray = new Mat();
                Imgproc.cvtColor(srcRGB, gray, Imgproc.COLOR_RGB2GRAY);
                Imgproc.morphologyEx(gray, dst, Imgproc.MORPH_GRADIENT, kernel);
                gray.release();
                break;
            }
            case 9: { // Top-hat
                Mat gray = new Mat();
                Imgproc.cvtColor(srcRGB, gray, Imgproc.COLOR_RGB2GRAY);
                Imgproc.morphologyEx(gray, dst, Imgproc.MORPH_TOPHAT, kernel);
                gray.release();
                break;
            }
            case 10: { // Black-hat
                Mat gray = new Mat();
                Imgproc.cvtColor(srcRGB, gray, Imgproc.COLOR_RGB2GRAY);
                Imgproc.morphologyEx(gray, dst, Imgproc.MORPH_BLACKHAT, kernel);
                gray.release();
                break;
            }

            // --- Color Pop ---
            case 11: // Color Pop Rojo
                dst = applyColorPopRGB(srcRGB, 0.0, 40.0, 60, 50);
                break;
            case 12: // Color Pop Verde
                dst = applyColorPopRGB(srcRGB, 100.0, 40.0, 60, 50);
                break;
            case 13: // Color Pop Azul
                dst = applyColorPopRGB(srcRGB, 240.0, 40.0, 60, 50);
                break;

            default: // Ninguno
                dst = srcRGB.clone();
                break;
        }

        srcRGB.release();
        return dst;
    }

    // Función auxiliar para Color Pop
    private Mat applyColorPopRGB(Mat srcRGB, double hDeg, double rDeg, int sMin, int vMin) {
        // HSV desde RGB
        Mat hsv = new Mat();
        Imgproc.cvtColor(srcRGB, hsv, Imgproc.COLOR_RGB2HSV);

        // Rango de tono con wrap-around
        double h1 = (hDeg - rDeg / 2.0 + 360.0) % 360.0;
        double h2 = (hDeg + rDeg / 2.0 + 360.0) % 360.0;
        int H1 = (int) Math.round(h1 / 2.0);
        int H2 = (int) Math.round(h2 / 2.0);

        // Máscara
        Mat mask = new Mat();
        if (H1 <= H2) {
            Core.inRange(hsv, new Scalar(H1, sMin, vMin), new Scalar(H2, 255, 255), mask);
        } else {
            Mat m1 = new Mat(), m2 = new Mat();
            Core.inRange(hsv, new Scalar(0,   sMin, vMin), new Scalar(H2, 255, 255), m1);
            Core.inRange(hsv, new Scalar(H1, sMin, vMin), new Scalar(180,255, 255), m2);
            Core.bitwise_or(m1, m2, mask);
            m1.release(); m2.release();
        }

        // Limpieza ligera
        Mat k = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, new Size(3,3));
        Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_OPEN, k);

        // Fondo gris (3 canales)
        Mat gray = new Mat();
        Imgproc.cvtColor(srcRGB, gray, Imgproc.COLOR_RGB2GRAY);
        Mat gray3 = new Mat();
        Imgproc.cvtColor(gray, gray3, Imgproc.COLOR_GRAY2RGB);

        // Componer: gris + color en la máscara
        Mat out = gray3.clone();
        srcRGB.copyTo(out, mask);

        // liberar
        hsv.release();
        mask.release();
        k.release();
        gray.release();
        gray3.release();

        return out;
    }
    private void processImage(ImageProxy image) {
        @androidx.camera.core.ExperimentalGetImage
        android.media.Image mediaImage = image.getImage();
        if (mediaImage != null) {
            runOnUiThread(() -> {
                Bitmap bitmap = previewView.getBitmap();
                if (bitmap != null) {
                    Mat mat = new Mat();
                    Utils.bitmapToMat(bitmap, mat);

                    Mat result = applyOperation(mat, selectedOperation);

                    Bitmap outBitmap = Bitmap.createBitmap(result.cols(), result.rows(), Bitmap.Config.ARGB_8888);
                    Utils.matToBitmap(result, outBitmap);

                    previewView.setForeground(new BitmapDrawable(getResources(), outBitmap));

                    mat.release();
                    result.release();
                }
            });
        }
        image.close();
    }

    private void applyMorphologicalOperation() {
        if (currentBitmap == null) return;

        Mat src = new Mat();
        Utils.bitmapToMat(currentBitmap, src);

        Mat result = applyOperation(src, selectedOperation);

        Bitmap resultBitmap = Bitmap.createBitmap(result.cols(), result.rows(), Bitmap.Config.ARGB_8888);
        Utils.matToBitmap(result, resultBitmap);

        imageOverlay.setImageBitmap(resultBitmap);

        src.release();
        result.release();
    }


    private void switchCamera() {
        if (lensFacing == CameraSelector.LENS_FACING_BACK) {
            lensFacing = CameraSelector.LENS_FACING_FRONT;
        } else {
            lensFacing = CameraSelector.LENS_FACING_BACK;
        }
        if (cameraProvider != null) {
            cameraProvider.unbindAll(); // 🔹 liberar cámara actual
            startCamera();              // 🔹 reiniciar con la nueva cámara
        }
    }
    @Override
    protected void onDestroy() {
        super.onDestroy();
        cameraExecutor.shutdown();
    }

    // permisos
    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CAMERA) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCamera();
            }
        }
    }
}


