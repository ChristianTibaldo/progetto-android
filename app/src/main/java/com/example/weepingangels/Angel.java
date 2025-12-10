package com.example.weepingangels;// Angel.java
import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.view.View;
import android.widget.ImageView;
import android.widget.FrameLayout;

public class Angel {
    private ImageView angelView;
    private Handler focusHandler;
    private Runnable focusRunnable;
    private Runnable survivalRunnable;
    private OnFocusListener focusListener;
    private OnJumpscareListener jumpscareListener;
    private boolean isFocused = false;
    private int focusTime = 0;
    private int survivalTime = 0;
    private int maxFocusTime = 2000;
    private int maxJumpscareTime = 20000;
    private float horizontalAngle;
    private float verticalAngle;
    private float x;
    private float y;
    private boolean isVisible;

    public interface OnFocusListener {
        void onAngelFocused();
    }

    public interface OnJumpscareListener {
        void onJumpscare();
    }

    public Angel(Context context) {
        angelView = new ImageView(context);

        // xml
        int size = 500;
        angelView.setLayoutParams(new FrameLayout.LayoutParams(size, size));

        // sprite
        angelView.setImageResource(context.getResources().getIdentifier("angel", "drawable", context.getPackageName()));
        angelView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        angelView.setAlpha(1.0f);
        angelView.setBackgroundColor(Color.TRANSPARENT);

        // handler
        focusHandler = new Handler();

        // click listener
        angelView.setOnClickListener(v -> {
            if (!isFocused) {
                startFocusing();
            }
        });

        // jumpscare timer
        startJumpscareTimer();
    }

    public void setPosition(float horizontalAngle, float verticalAngle) {
        this.horizontalAngle = horizontalAngle;
        this.verticalAngle = verticalAngle;
    }

    public float getHorizontalAngle() {
        return horizontalAngle;
    }

    public float getVerticalAngle() {
        return verticalAngle;
    }

    public void updateScreenPosition(float cameraHorizontalAngle, float cameraVerticalAngle, int screenWidth, int screenHeight) {
        // angle difference
        float deltaHorizontalAngle = normalize(horizontalAngle - cameraHorizontalAngle);
        float deltaVerticalAngle = verticalAngle - cameraVerticalAngle;

        // field of view
        float fovHorizontal = 80f;
        float fovVertical = 60f;

        // visibility
        if (Math.abs(deltaHorizontalAngle) < fovHorizontal && Math.abs(deltaVerticalAngle) < fovVertical) {
            isVisible = true;

            x = (screenWidth / 2f) + (deltaHorizontalAngle / fovHorizontal) * (screenWidth / 2f);
            y = (screenHeight / 2f) + (deltaVerticalAngle / fovVertical) * (screenHeight / 2f);

            angelView.setX(x - angelView.getWidth() / 2f);
            angelView.setY(y - angelView.getHeight() / 2f);
            angelView.setVisibility(View.VISIBLE);
        } else {
            isVisible = false;
            angelView.setVisibility(View.GONE);
            if (isFocused) {
                stopFocusing();
            }
        }
    }

    private float normalize(float angle) {
        angle = angle % 360;
        if (angle > 180) {
            angle -= 360;
        } else if (angle < -180) {
            angle += 360;
        }
        return angle;
    }

    public View getView() {
        return angelView;
    }

    public void setOnFocusListener(OnFocusListener listener) {
        this.focusListener = listener;
    }

    public void setOnJumpscareListener(OnJumpscareListener listener) {
        this.jumpscareListener = listener;
    }

    public void startFocusingFromOutside() {
        if (!isFocused) {
            startFocusing();
        }
    }

    private void startJumpscareTimer() {
        survivalTime = 0;
        survivalRunnable = new Runnable() {
            @Override
            public void run() {
                survivalTime += 100;

                if (survivalTime >= maxJumpscareTime) {
                    if (jumpscareListener != null) {
                        jumpscareListener.onJumpscare();
                    }
                } else {
                    focusHandler.postDelayed(this, 100);
                }
            }
        };
        focusHandler.postDelayed(survivalRunnable, 100);
    }

    private void startFocusing() {
        if (isFocused) return;

        isFocused = true;
        focusTime = 0;

        focusRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isFocused || !isVisible) {
                    stopFocusing();
                    return;
                }

                focusTime += 100;

                // fade out
                float progress = focusTime / (float) maxFocusTime;
                float alpha = 1.0f - progress;
                angelView.setAlpha(Math.max(0.1f, alpha));

                if (focusTime >= maxFocusTime) {
                    if (focusListener != null) {
                        focusListener.onAngelFocused();
                    }
                } else {
                    focusHandler.postDelayed(this, 100);
                }
            }
        };

        focusHandler.post(focusRunnable);
    }

    private void stopFocusing() {
        isFocused = false;
        focusTime = 0;
        focusHandler.removeCallbacks(focusRunnable);
        angelView.setAlpha(1.0f);
    }

    public void cleanup() {
        focusHandler.removeCallbacksAndMessages(null);
        if (focusRunnable != null) {
            focusHandler.removeCallbacks(focusRunnable);
        }
        if (survivalRunnable != null) {
            focusHandler.removeCallbacks(survivalRunnable);
        }
    }
}