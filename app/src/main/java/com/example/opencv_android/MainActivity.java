package com.example.opencv_android;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.Spinner;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import org.opencv.android.OpenCVLoader;
import org.opencv.android.Utils;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

import java.io.IOException;

public class MainActivity extends AppCompatActivity {

    private ImageView imageView;
    private Spinner spinnerMorph;
    private Bitmap currentBitmap;

    private ActivityResultLauncher<Intent> cameraLauncher;
    private ActivityResultLauncher<Intent> galleryLauncher;

    static {
        if (!OpenCVLoader.initDebug()) {
            System.out.println("OpenCV no se pudo cargar");
        } else {
            System.out.println("OpenCV cargado correctamente");
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        imageView = findViewById(R.id.imageView);
        spinnerMorph = findViewById(R.id.spinnerMorph);
        Button btnCamera = findViewById(R.id.btnCamera);
        Button btnGallery = findViewById(R.id.btnGallery);
        Button btnApply = findViewById(R.id.btnApply);

        // Lista de operaciones morfológicas
        String[] operations = {
                "Escala de grises",
                "Binarización",
                "Desenfoque Gaussiano",
                "Detección de bordes (Canny)",
                "Erosión",
                "Dilatación",
                "Apertura",
                "Cierre",
                "Gradiente",
                "Top-hat",
                "Black-hat"
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, operations);
        spinnerMorph.setAdapter(adapter);

        //Lanzador para la cámara
        cameraLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK) {
                        Intent data = result.getData();
                        if (data != null && data.getExtras() != null) {
                            currentBitmap = (Bitmap) data.getExtras().get("data");
                            imageView.setImageBitmap(currentBitmap);
                        }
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
                                imageView.setImageBitmap(currentBitmap);
                            } catch (IOException e) {
                                e.printStackTrace();
                            }
                        }
                    }
                });

        btnCamera.setOnClickListener(v -> {
            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            cameraLauncher.launch(intent);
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
    }

    private void applyMorphologicalOperation() {
        if (currentBitmap == null) return;

        // Convertir Bitmap → Mat
        Mat src = new Mat();
        Utils.bitmapToMat(currentBitmap, src);

        Mat dst = new Mat();
        Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, new Size(5, 5));

        String selected = spinnerMorph.getSelectedItem().toString();

        switch (selected) {
            case "Escala de grises":
                Imgproc.cvtColor(src, dst, Imgproc.COLOR_BGR2GRAY);
                break;

            case "Binarización":
                Imgproc.cvtColor(src, src, Imgproc.COLOR_BGR2GRAY);
                Imgproc.threshold(src, dst, 128, 255, Imgproc.THRESH_BINARY);
                break;

            case "Desenfoque Gaussiano":
                Imgproc.GaussianBlur(src, dst, new Size(9, 9), 0);
                break;

            case "Detección de bordes (Canny)":
                Imgproc.cvtColor(src, src, Imgproc.COLOR_BGR2GRAY);
                Imgproc.Canny(src, dst, 100, 200);
                break;

            case "Erosión":
                Imgproc.cvtColor(src, src, Imgproc.COLOR_BGR2GRAY);
                Imgproc.erode(src, dst, kernel);
                break;

            case "Dilatación":
                Imgproc.cvtColor(src, src, Imgproc.COLOR_BGR2GRAY);
                Imgproc.dilate(src, dst, kernel);
                break;

            case "Apertura":
                Imgproc.cvtColor(src, src, Imgproc.COLOR_BGR2GRAY);
                Imgproc.morphologyEx(src, dst, Imgproc.MORPH_OPEN, kernel);
                break;

            case "Cierre":
                Imgproc.cvtColor(src, src, Imgproc.COLOR_BGR2GRAY);
                Imgproc.morphologyEx(src, dst, Imgproc.MORPH_CLOSE, kernel);
                break;

            case "Gradiente":
                Imgproc.cvtColor(src, src, Imgproc.COLOR_BGR2GRAY);
                Imgproc.morphologyEx(src, dst, Imgproc.MORPH_GRADIENT, kernel);
                break;

            case "Top-hat":
                Imgproc.cvtColor(src, src, Imgproc.COLOR_BGR2GRAY);
                Imgproc.morphologyEx(src, dst, Imgproc.MORPH_TOPHAT, kernel);
                break;

            case "Black-hat":
                Imgproc.cvtColor(src, src, Imgproc.COLOR_BGR2GRAY);
                Imgproc.morphologyEx(src, dst, Imgproc.MORPH_BLACKHAT, kernel);
                break;
        }

        // Convertir Mat → Bitmap
        Bitmap resultBitmap = Bitmap.createBitmap(dst.cols(), dst.rows(), Bitmap.Config.ARGB_8888);
        Utils.matToBitmap(dst, resultBitmap);

        imageView.setImageBitmap(resultBitmap);
    }
}