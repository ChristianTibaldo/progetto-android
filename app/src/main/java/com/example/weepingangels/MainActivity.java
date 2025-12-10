package com.example.weepingangels;// MainActivity.java
import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutionException;

public class MainActivity extends AppCompatActivity implements SensorEventListener {
    private static final int CAMERA_PERMISSION_CODE = 100;
    private PreviewView previewView;
    private FrameLayout gameContainer;
    private FrameLayout menuContainer;
    private ProcessCameraProvider cameraProvider;
    private List<Angel> angels;
    private Handler spawnHandler;
    private Random random;
    private boolean isGameActive = false;

    // Sound effects
    private MediaPlayer angelSound;
    private MediaPlayer jumpscareSound;

    // Sensor variables
    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private float[] rotationMatrix = new float[9];
    private float[] orientation = new float[3];
    private float horizontalAngle = 0f;
    private float verticalAngle = 0f;
    private float alpha = 1.0f;
    private float filteredHorizontalAngle = 0f;
    private float filteredVerticalAngle = 0f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        previewView = findViewById(R.id.previewView);
        gameContainer = findViewById(R.id.gameContainer);
        menuContainer = findViewById(R.id.menuContainer);

        TextView playButton = findViewById(R.id.playButton);
        playButton.setOnClickListener(v -> startGameFromMenu());

        angels = new ArrayList<>();
        random = new Random();
        spawnHandler = new Handler();

        // sfx
        int angelSoundId = getResources().getIdentifier("angel", "raw", getPackageName());
        int jumpscareSoundId = getResources().getIdentifier("jumpscare", "raw", getPackageName());
        if (angelSoundId != 0) {
            angelSound = MediaPlayer.create(this, angelSoundId);
            if (angelSound != null) {
                angelSound.setVolume(0.3f, 0.3f);
            }
        }
        if (jumpscareSoundId != 0) {
            jumpscareSound = MediaPlayer.create(this, jumpscareSoundId);
            if (jumpscareSound != null) {
                jumpscareSound.setVolume(1.0f, 1.0f);
            }
        }

        // sensors
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);

        // menu
        showMainMenu();

        // camera permission
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION_CODE);
        }
    }

    private void showMainMenu() {
        isGameActive = false;
        menuContainer.setVisibility(View.VISIBLE);
        gameContainer.setVisibility(View.GONE);

        if (rotationSensor != null) {
            sensorManager.unregisterListener(this);
        }
    }

    private void startGameFromMenu() {
        isGameActive = true;
        menuContainer.setVisibility(View.GONE);
        gameContainer.setVisibility(View.VISIBLE);

        if (rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_FASTEST);
        }

        startGame();
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                cameraProvider = cameraProviderFuture.get();
                bindPreview(cameraProvider);
            } catch (ExecutionException | InterruptedException e) {
                Toast.makeText(this, "Error starting camera: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindPreview(@NonNull ProcessCameraProvider cameraProvider) {
        Preview preview = new Preview.Builder().build();

        CameraSelector cameraSelector = new CameraSelector.Builder().requireLensFacing(CameraSelector.LENS_FACING_BACK).build();

        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        cameraProvider.unbindAll();
        cameraProvider.bindToLifecycle(this, cameraSelector, preview);
    }

    private void startGame() {
        for (int i = 0; i < 3; i++) {
            spawnAngel();
        }
        startAngelSpawner();
    }

    private void startAngelSpawner() {
        spawnHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (angels.size() < 8) {
                    spawnAngel();
                }
                spawnHandler.postDelayed(this, 8000);
            }
        }, 8000);
    }

    private void spawnAngel() {
        Angel angel = new Angel(this);

        float horizontalAngle = 0;
        float verticalAngle = 0;
        boolean validPosition = false;
        int attempts = 0;

        while (!validPosition && attempts < 20) {
            horizontalAngle = random.nextFloat() * 360f - 180f;
            verticalAngle = random.nextFloat() * 40f - 20f;

            // check if valid position
            validPosition = true;
            for (Angel existingAngel : angels) {
                float angleDiff = getAngleDifference(horizontalAngle, verticalAngle, existingAngel.getHorizontalAngle(), existingAngel.getVerticalAngle());
                if (angleDiff < 50f) {
                    validPosition = false;
                    break;
                }
            }
            attempts++;
        }

        angel.setPosition(horizontalAngle, verticalAngle);

        View angelView = angel.getView();
        angelView.setOnClickListener(v -> {
            playSound(angelSound);
            angel.startFocusingFromOutside();
        });

        angel.setOnFocusListener(() -> {
            removeAngel(angel);
        });

        angel.setOnJumpscareListener(() -> {
            triggerJumpscare();
        });

        gameContainer.addView(angel.getView());
        angels.add(angel);

        updateAngelPositions();
    }

    private float getAngleDifference(float az1, float p1, float az2, float p2) {
        float deltaAz = normalize(az1 - az2);
        float deltaP = p1 - p2;
        return (float) Math.sqrt(deltaAz * deltaAz + deltaP * deltaP);
    }

    private float normalize(float angle) {
        while (angle > 180) angle -= 360;
        while (angle < -180) angle += 360;
        return angle;
    }

    private void removeAngel(Angel angel) {
        angel.cleanup();
        gameContainer.removeView(angel.getView());
        angels.remove(angel);
    }

    private void playSound(MediaPlayer sound) {
        if (sound != null) {
            try {
                sound.seekTo(0);
                sound.start();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private void triggerJumpscare() {
        // stop spawning
        spawnHandler.removeCallbacksAndMessages(null);

        playSound(jumpscareSound);

        // jumpscare sprite
        ImageView jumpscareView = new ImageView(this);
        jumpscareView.setId(View.generateViewId());
        jumpscareView.setLayoutParams(new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        jumpscareView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int drawableId = getResources().getIdentifier("jumpscare", "drawable", getPackageName());
        if (drawableId != 0) {
            jumpscareView.setImageResource(drawableId);
        }
        jumpscareView.setBackgroundColor(Color.BLACK);
        jumpscareView.setZ(1000);

        final int jumpscareId = jumpscareView.getId();
        gameContainer.addView(jumpscareView);

        // back to menu
        new Handler().postDelayed(() -> {
            View js = gameContainer.findViewById(jumpscareId);
            if (js != null) {
                gameContainer.removeView(js);
            }

            spawnHandler.removeCallbacksAndMessages(null);
            for (Angel angel : new ArrayList<>(angels)) {
                angel.cleanup();
                gameContainer.removeView(angel.getView());
            }
            angels.clear();
            gameContainer.removeAllViews();

            showMainMenu();
        }, 2000);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            float[] rotationMatrixTemp = new float[9];
            SensorManager.getRotationMatrixFromVector(rotationMatrixTemp, event.values);

            SensorManager.remapCoordinateSystem(rotationMatrixTemp, SensorManager.AXIS_X, SensorManager.AXIS_Z, rotationMatrix);

            SensorManager.getOrientation(rotationMatrix, orientation);

            float newHorizontalAngle = (float) Math.toDegrees(orientation[0]);
            float newVerticalAngle = (float) Math.toDegrees(orientation[1]);

            if (filteredHorizontalAngle == 0f && filteredVerticalAngle == 0f) {
                filteredHorizontalAngle = newHorizontalAngle;
                filteredVerticalAngle = newVerticalAngle;
            } else {
                float azimuthDiff = newHorizontalAngle - filteredHorizontalAngle;
                if (azimuthDiff > 180) {
                    azimuthDiff -= 360;
                } else if (azimuthDiff < -180) {
                    azimuthDiff += 360;
                }
                filteredHorizontalAngle = filteredHorizontalAngle + alpha * azimuthDiff;

                if (filteredHorizontalAngle > 180) {
                    filteredHorizontalAngle -= 360;
                } else if (filteredHorizontalAngle < -180) {
                    filteredHorizontalAngle += 360;
                }

                filteredVerticalAngle = filteredVerticalAngle + alpha * (newVerticalAngle - filteredVerticalAngle);
            }

            horizontalAngle = filteredHorizontalAngle;
            verticalAngle = filteredVerticalAngle;

            updateAngelPositions();
        }
    }

    private void updateAngelPositions() {
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;

        for (Angel angel : angels) {
            angel.updateScreenPosition(horizontalAngle, verticalAngle, screenWidth, screenHeight);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    @Override
    protected void onResume() {
        super.onResume();
        if (isGameActive && rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_FASTEST);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(this);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == CAMERA_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCamera();
            } else {
                Toast.makeText(this, "Camera permission denied", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        spawnHandler.removeCallbacksAndMessages(null);
        for (Angel angel : angels) {
            angel.cleanup();
        }
        if (angelSound != null) {
            angelSound.release();
        }
        if (jumpscareSound != null) {
            jumpscareSound.release();
        }
    }
}