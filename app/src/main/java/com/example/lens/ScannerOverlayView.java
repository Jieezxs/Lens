package com.example.lens;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

public class ScannerOverlayView extends View {

    private static final float MIN_BOX_WIDTH_DP = 110f;
    private static final float MIN_BOX_HEIGHT_DP = 90f;
    private static final float HANDLE_RADIUS_DP = 28f;

    public interface OnOutsideTapListener {
        void onOutsideTap(float x, float y);
    }

    private Paint scrimPaint;
    private Paint cornerPaint;
    private Path scrimPath;
    private Path cornerPath;
    private RectF scanRect;

    private float cornerRadius;
    private float cornerLength;
    private float minBoxWidth;
    private float minBoxHeight;
    private float handleRadius;

    private boolean initialized = false;
    private OnOutsideTapListener outsideTapListener;

    private enum DragMode {
        NONE, MOVE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
    }

    private DragMode dragMode = DragMode.NONE;
    private float lastX = 0f;
    private float lastY = 0f;

    public ScannerOverlayView(Context context) {
        super(context);
        init();
    }

    public ScannerOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ScannerOverlayView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    public void setOnOutsideTapListener(@Nullable OnOutsideTapListener listener) {
        this.outsideTapListener = listener;
    }

    private void init() {
        float density = getResources().getDisplayMetrics().density;
        cornerRadius = 24f * density;
        cornerLength = 34f * density;
        minBoxWidth = MIN_BOX_WIDTH_DP * density;
        minBoxHeight = MIN_BOX_HEIGHT_DP * density;
        handleRadius = HANDLE_RADIUS_DP * density;

        scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        scrimPaint.setColor(Color.parseColor("#66000000"));
        scrimPaint.setStyle(Paint.Style.FILL);

        cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cornerPaint.setColor(Color.parseColor("#E2E8F0"));
        cornerPaint.setStyle(Paint.Style.STROKE);
        cornerPaint.setStrokeWidth(3.5f * density);
        cornerPaint.setStrokeCap(Paint.Cap.ROUND);

        scrimPath = new Path();
        cornerPath = new Path();
        scanRect = new RectF();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;

        if (!initialized) {
            float boxWidth = w * 0.72f;
            float boxHeight = h * 0.62f;

            float left = (w - boxWidth) / 2f;
            float top = (h - boxHeight) / 2f;
            float right = left + boxWidth;
            float bottom = top + boxHeight;

            scanRect.set(left, top, right, bottom);
            initialized = true;
        } else {
            clampScanRect(w, h);
        }

        rebuildPaths(w, h);
    }

    private void clampScanRect(int w, int h) {
        float effMinW = Math.min(minBoxWidth, w);
        float effMinH = Math.min(minBoxHeight, h);

        if (scanRect.width() < effMinW) {
            float cx = scanRect.centerX();
            scanRect.left = cx - effMinW / 2f;
            scanRect.right = cx + effMinW / 2f;
        }
        if (scanRect.height() < effMinH) {
            float cy = scanRect.centerY();
            scanRect.top = cy - effMinH / 2f;
            scanRect.bottom = cy + effMinH / 2f;
        }

        if (scanRect.left < 0f) {
            scanRect.offset(-scanRect.left, 0f);
        }
        if (scanRect.right > w) {
            scanRect.offset(w - scanRect.right, 0f);
        }
        if (scanRect.top < 0f) {
            scanRect.offset(0f, -scanRect.top);
        }
        if (scanRect.bottom > h) {
            scanRect.offset(0f, h - scanRect.bottom);
        }

        scanRect.left = Math.max(0f, scanRect.left);
        scanRect.top = Math.max(0f, scanRect.top);
        scanRect.right = Math.min(w, scanRect.right);
        scanRect.bottom = Math.min(h, scanRect.bottom);
    }

    private void rebuildPaths(int w, int h) {
        float left = scanRect.left;
        float top = scanRect.top;
        float right = scanRect.right;
        float bottom = scanRect.bottom;

        float r = Math.min(cornerRadius, Math.min(scanRect.width(), scanRect.height()) * 0.35f);
        float len = Math.min(cornerLength, Math.min(scanRect.width(), scanRect.height()) * 0.45f);

        scrimPath.reset();
        scrimPath.setFillType(Path.FillType.EVEN_ODD);
        scrimPath.addRect(0f, 0f, w, h, Path.Direction.CW);
        scrimPath.addRoundRect(scanRect, r, r, Path.Direction.CW);

        cornerPath.reset();

        cornerPath.moveTo(left, top + len);
        cornerPath.lineTo(left, top + r);
        cornerPath.arcTo(left, top, left + 2f * r, top + 2f * r, 180f, 90f, false);
        cornerPath.lineTo(left + len, top);

        cornerPath.moveTo(right - len, top);
        cornerPath.lineTo(right - r, top);
        cornerPath.arcTo(right - 2f * r, top, right, top + 2f * r, 270f, 90f, false);
        cornerPath.lineTo(right, top + len);

        cornerPath.moveTo(right, bottom - len);
        cornerPath.lineTo(right, bottom - r);
        cornerPath.arcTo(right - 2f * r, bottom - 2f * r, right, bottom, 0f, 90f, false);
        cornerPath.lineTo(right - len, bottom);

        cornerPath.moveTo(left + len, bottom);
        cornerPath.lineTo(left + r, bottom);
        cornerPath.arcTo(left, bottom - 2f * r, left + 2f * r, bottom, 90f, 90f, false);
        cornerPath.lineTo(left, bottom - len);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!initialized || scanRect.isEmpty()) return;
        canvas.drawPath(scrimPath, scrimPaint);
        canvas.drawPath(cornerPath, cornerPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!initialized) return false;

        float x = event.getX();
        float y = event.getY();
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return false;

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragMode = detectDragMode(x, y);
                lastX = x;
                lastY = y;
                if (dragMode == DragMode.NONE && outsideTapListener != null) {
                    outsideTapListener.onOutsideTap(x, y);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (dragMode == DragMode.NONE) return false;
                float dx = x - lastX;
                float dy = y - lastY;

                switch (dragMode) {
                    case MOVE:
                        float boxW = scanRect.width();
                        float boxH = scanRect.height();
                        float newLeft = Math.max(0f, Math.min(scanRect.left + dx, w - boxW));
                        float newTop = Math.max(0f, Math.min(scanRect.top + dy, h - boxH));
                        scanRect.offsetTo(newLeft, newTop);
                        break;

                    case TOP_LEFT:
                        scanRect.left = Math.max(0f, Math.min(scanRect.left + dx, scanRect.right - minBoxWidth));
                        scanRect.top = Math.max(0f, Math.min(scanRect.top + dy, scanRect.bottom - minBoxHeight));
                        break;

                    case TOP_RIGHT:
                        scanRect.right = Math.min(w, Math.max(scanRect.right + dx, scanRect.left + minBoxWidth));
                        scanRect.top = Math.max(0f, Math.min(scanRect.top + dy, scanRect.bottom - minBoxHeight));
                        break;

                    case BOTTOM_LEFT:
                        scanRect.left = Math.max(0f, Math.min(scanRect.left + dx, scanRect.right - minBoxWidth));
                        scanRect.bottom = Math.min(h, Math.max(scanRect.bottom + dy, scanRect.top + minBoxHeight));
                        break;

                    case BOTTOM_RIGHT:
                        scanRect.right = Math.min(w, Math.max(scanRect.right + dx, scanRect.left + minBoxWidth));
                        scanRect.bottom = Math.min(h, Math.max(scanRect.bottom + dy, scanRect.top + minBoxHeight));
                        break;
                }

                lastX = x;
                lastY = y;
                rebuildPaths(w, h);
                invalidate();
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragMode = DragMode.NONE;
                performClick();
                return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private DragMode detectDragMode(float x, float y) {
        if (Math.hypot(x - scanRect.left, y - scanRect.top) <= handleRadius) {
            return DragMode.TOP_LEFT;
        }
        if (Math.hypot(x - scanRect.right, y - scanRect.top) <= handleRadius) {
            return DragMode.TOP_RIGHT;
        }
        if (Math.hypot(x - scanRect.left, y - scanRect.bottom) <= handleRadius) {
            return DragMode.BOTTOM_LEFT;
        }
        if (Math.hypot(x - scanRect.right, y - scanRect.bottom) <= handleRadius) {
            return DragMode.BOTTOM_RIGHT;
        }
        if (scanRect.contains(x, y)) {
            return DragMode.MOVE;
        }
        return DragMode.NONE;
    }

    public RectF getNormalizedScanRect() {
        if (getWidth() == 0 || getHeight() == 0) {
            return new RectF(0f, 0f, 1f, 1f);
        }
        return new RectF(
                scanRect.left / getWidth(),
                scanRect.top / getHeight(),
                scanRect.right / getWidth(),
                scanRect.bottom / getHeight()
        );
    }
}