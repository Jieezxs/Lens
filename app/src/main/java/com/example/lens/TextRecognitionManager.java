package com.example.lens;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.RectF;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class TextRecognitionManager {

    private final TextRecognizer latinRecognizer;
    private final TextRecognizer koreanRecognizer;

    public interface OnOcrResultListener {
        void onSuccess(String recognizedText);
        void onFailure(Exception e);
    }

    private static class PositionedLine {
        final String text;
        final int centerY;
        final int left;
        final int height;

        PositionedLine(String text, int centerY, int left, int height) {
            this.text = text;
            this.centerY = centerY;
            this.left = left;
            this.height = height;
        }
    }

    public TextRecognitionManager() {
        latinRecognizer = TextRecognition.getClient(
                TextRecognizerOptions.DEFAULT_OPTIONS
        );
        koreanRecognizer = TextRecognition.getClient(
                new KoreanTextRecognizerOptions.Builder().build()
        );
    }

    public void processImage(Bitmap croppedBitmap, int selectedPosition, OnOcrResultListener listener) {
        if (croppedBitmap == null) {
            listener.onFailure(new Exception("Null bitmap"));
            return;
        }

        InputImage image = InputImage.fromBitmap(croppedBitmap, 0);

        if (selectedPosition == 0) {
            latinRecognizer.process(image)
                    .addOnSuccessListener(latinResult -> {
                        String latinText = extractCleanText(latinResult);
                        koreanRecognizer.process(image)
                                .addOnSuccessListener(koreanResult -> {
                                    String koreanText = extractCleanText(koreanResult);
                                    String chosenText = pickBetterOcrText(latinText, koreanText);
                                    listener.onSuccess(chosenText);
                                })
                                .addOnFailureListener(e -> listener.onSuccess(latinText));
                    })
                    .addOnFailureListener(listener::onFailure);
            return;
        }

        TextRecognizer activeRecognizer = (selectedPosition == 3)
                ? koreanRecognizer
                : latinRecognizer;

        activeRecognizer.process(image)
                .addOnSuccessListener(text -> {
                    String extracted = extractCleanText(text);
                    listener.onSuccess(extracted);
                })
                .addOnFailureListener(listener::onFailure);
    }

    public Bitmap prepareBitmapForOcr(Bitmap source) {
        if (source == null) return null;
        int w = source.getWidth();
        int h = source.getHeight();
        if (w <= 0 || h <= 0) return source;

        if (w < 800 || h < 800) {
            float scale = Math.max(800f / w, 800f / h);
            int targetW = Math.min(2400, Math.round(w * scale));
            int targetH = Math.min(2400, Math.round(h * scale));
            return Bitmap.createScaledBitmap(source, targetW, targetH, true);
        }
        return source;
    }

    public Bitmap cropToScanBox(Bitmap source, RectF normalizedScanRect) {
        if (source == null || normalizedScanRect == null || normalizedScanRect.isEmpty()) {
            return source;
        }

        int width = source.getWidth();
        int height = source.getHeight();

        float left = normalizedScanRect.left * width;
        float top = normalizedScanRect.top * height;
        float boxWidth = normalizedScanRect.width() * width;
        float boxHeight = normalizedScanRect.height() * height;

        int cropLeft = Math.max(0, Math.round(left));
        int cropTop = Math.max(0, Math.round(top));
        int cropWidth = Math.min(width - cropLeft, Math.round(boxWidth));
        int cropHeight = Math.min(height - cropTop, Math.round(boxHeight));

        if (cropWidth <= 0 || cropHeight <= 0) {
            return source;
        }

        return Bitmap.createBitmap(source, cropLeft, cropTop, cropWidth, cropHeight);
    }

    private String pickBetterOcrText(String latinText, String koreanText) {
        if (latinText == null) latinText = "";
        if (koreanText == null) koreanText = "";

        if (koreanText.isEmpty()) return latinText;
        if (latinText.isEmpty()) return koreanText;

        int hangulCount = 0;
        for (int i = 0; i < koreanText.length(); i++) {
            char c = koreanText.charAt(i);
            if ((c >= '\uAC00' && c <= '\uD7A3') || (c >= '\u3131' && c <= '\u318E')) {
                hangulCount++;
            }
        }

        int latinLetters = 0;
        for (int i = 0; i < latinText.length(); i++) {
            char c = latinText.charAt(i);
            if (Character.isLetter(c) && c < 128) {
                latinLetters++;
            }
        }

        if (hangulCount >= 2 && hangulCount >= latinLetters) {
            return koreanText;
        }

        if (latinLetters > 0 && latinLetters >= hangulCount) {
            return latinText;
        }

        return koreanText.length() >= latinText.length() ? koreanText : latinText;
    }

    public String extractCleanText(Text visionText) {
        if (visionText == null) return "";

        List<PositionedLine> lines = new ArrayList<>();
        for (Text.TextBlock block : visionText.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                String rawLine = line.getText();
                if (rawLine == null) continue;

                String cleanedLine = rawLine.trim().replaceAll("\\s+", " ");
                if (cleanedLine.isEmpty()) continue;

                Rect box = line.getBoundingBox();
                int centerY = (box != null) ? box.centerY() : 0;
                int left = (box != null) ? box.left : 0;
                int height = (box != null) ? box.height() : 20;

                lines.add(new PositionedLine(cleanedLine, centerY, left, height));
            }
        }

        if (lines.isEmpty()) {
            return visionText.getText().trim();
        }

        Collections.sort(lines, (a, b) -> {
            int rowThreshold = Math.max(14, Math.min(a.height, b.height) / 2);
            if (Math.abs(a.centerY - b.centerY) <= rowThreshold) {
                return Integer.compare(a.left, b.left);
            }
            return Integer.compare(a.centerY, b.centerY);
        });

        StringBuilder cleanBuilder = new StringBuilder();
        for (PositionedLine item : lines) {
            if (cleanBuilder.length() > 0) {
                cleanBuilder.append("\n");
            }
            cleanBuilder.append(item.text);
        }

        return cleanBuilder.toString().trim();
    }

    public void close() {
        if (latinRecognizer != null) {
            latinRecognizer.close();
        }
        if (koreanRecognizer != null) {
            koreanRecognizer.close();
        }
    }
}