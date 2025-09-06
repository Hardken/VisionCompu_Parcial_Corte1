package com.example.opencv_android;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;
import android.util.Log;
import android.widget.ArrayAdapter;
import android.widget.Spinner;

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
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private PreviewView previewView;
    private int lensFacing = CameraSelector.LENS_FACING_BACK;
    private ProcessCameraProvider cameraProvider;
    private ExecutorService cameraExecutor;
    private Spinner spinnerOperations;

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
        cameraExecutor = Executors.newSingleThreadExecutor();
        spinnerOperations = findViewById(R.id.spinnerOperations);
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
                "Black-hat"                     // case 10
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

    private void processImage(ImageProxy image) {
        @androidx.camera.core.ExperimentalGetImage
        android.media.Image mediaImage = image.getImage();
        if (mediaImage != null) {
            runOnUiThread(() -> {
                Bitmap bitmap = previewView.getBitmap();
                if (bitmap != null) {
                    // Convertir Bitmap a Mat
                    Mat mat = new Mat();
                    Utils.bitmapToMat(bitmap, mat);

                    Mat result = new Mat();
                    Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, new Size(5, 5));

                    switch (selectedOperation) {
                        case 0: // Canny
                            Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2GRAY);
                            Imgproc.Canny(mat, result, 100, 200);
                            break;

                        case 1: // Escala de grises
                            Imgproc.cvtColor(mat, result, Imgproc.COLOR_BGR2GRAY);
                            break;

                        case 2: // Binarización
                            Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2GRAY);
                            Imgproc.threshold(mat, result, 128, 255, Imgproc.THRESH_BINARY);
                            break;

                        case 3: // Desenfoque Gaussiano
                            Imgproc.GaussianBlur(mat, result, new Size(9, 9), 0);
                            break;

                        case 4: // Erosión
                            Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2GRAY);
                            Imgproc.erode(mat, result, kernel);
                            break;

                        case 5: // Dilatación
                            Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2GRAY);
                            Imgproc.dilate(mat, result, kernel);
                            break;

                        case 6: // Apertura
                            Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2GRAY);
                            Imgproc.morphologyEx(mat, result, Imgproc.MORPH_OPEN, kernel);
                            break;

                        case 7: // Cierre
                            Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2GRAY);
                            Imgproc.morphologyEx(mat, result, Imgproc.MORPH_CLOSE, kernel);
                            break;

                        case 8: // Gradiente
                            Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2GRAY);
                            Imgproc.morphologyEx(mat, result, Imgproc.MORPH_GRADIENT, kernel);
                            break;

                        default: // Ninguno
                            result = mat.clone();
                            break;
                    }

                    // Convertir Mat a Bitmap
                    Bitmap outBitmap = Bitmap.createBitmap(result.cols(), result.rows(), Bitmap.Config.ARGB_8888);
                    Utils.matToBitmap(result, outBitmap);

                    // Mostrar sobre la cámara
                    previewView.setForeground(new android.graphics.drawable.BitmapDrawable(getResources(), outBitmap));

                    // Liberar memoria
                    mat.release();
                    result.release();
                }
            });
        }
        image.close();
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


