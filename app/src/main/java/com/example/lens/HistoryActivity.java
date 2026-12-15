package com.example.lens;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

public class HistoryActivity extends AppCompatActivity {

    private FirestoreManager firestoreManager;
    private HistoryAdapter adapter;
    private List<HistoryItem> historyList;
    private ListenerRegistration historyListener;
    private TextView tvHistoryTotal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        firestoreManager = new FirestoreManager();

        RecyclerView rvHistory = findViewById(R.id.rvHistory);
        Button btnBack = findViewById(R.id.btnBack);
        tvHistoryTotal = findViewById(R.id.tvHistoryTotal);

        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        rvHistory.setLayoutManager(new LinearLayoutManager(this));

        historyList = new ArrayList<>();
        adapter = new HistoryAdapter(historyList);
        rvHistory.setAdapter(adapter);

        loadTranslationHistory();
    }

    private void loadTranslationHistory() {
        historyListener = firestoreManager.listenToHistory(new FirestoreManager.OnHistoryLoadedListener() {
            @Override
            public void onLoaded(List<HistoryItem> historyItems) {
                historyList.clear();
                historyList.addAll(historyItems);
                if (tvHistoryTotal != null) {
                    tvHistoryTotal.setText("Total Translations: " + historyList.size());
                }
                adapter.notifyDataSetChanged();
            }

            @Override
            public void onError(Exception e) {
                Toast.makeText(HistoryActivity.this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void deleteHistoryItem(String documentId) {
        firestoreManager.deleteHistoryItem(documentId, new FirestoreManager.OnDeleteListener() {
            @Override
            public void onSuccess() {
                Toast.makeText(HistoryActivity.this, "Record deleted!", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(Exception e) {
                Toast.makeText(HistoryActivity.this, "Delete failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (historyListener != null) {
            historyListener.remove();
        }
    }

    public static class HistoryItem {
        String id, originalText, translatedText, sourceLang, targetLang, formattedTime;

        public HistoryItem(String id, String originalText, String translatedText, String sourceLang, String targetLang, String formattedTime) {
            this.id = id;
            this.originalText = originalText != null ? originalText : "";
            this.translatedText = translatedText != null ? translatedText : "";
            this.sourceLang = (sourceLang != null && !sourceLang.isEmpty()) ? sourceLang : "Original";
            this.targetLang = (targetLang != null && !targetLang.isEmpty()) ? targetLang : "Translated";
            this.formattedTime = formattedTime != null ? formattedTime : "";
        }
    }

    class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.ViewHolder> {
        private final List<HistoryItem> items;

        HistoryAdapter(List<HistoryItem> items) {
            this.items = items;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_history, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            HistoryItem item = items.get(position);
            holder.tvTimestamp.setText(item.formattedTime);
            holder.tvOriginal.setText(item.sourceLang + ": " + item.originalText);
            holder.tvTranslated.setText(item.translatedText.isEmpty()
                    ? "Not translated yet"
                    : item.targetLang + ": " + item.translatedText);

            holder.btnDelete.setOnClickListener(v -> {
                new AlertDialog.Builder(HistoryActivity.this)
                        .setTitle("Delete History")
                        .setMessage("Are you sure you want to delete this record?")
                        .setPositiveButton("Delete", (dialog, which) -> deleteHistoryItem(item.id))
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvTimestamp, tvOriginal, tvTranslated;
            Button btnDelete;

            ViewHolder(View itemView) {
                super(itemView);
                tvTimestamp = itemView.findViewById(R.id.tvHistoryTimestamp);
                tvOriginal = itemView.findViewById(R.id.tvOriginal);
                tvTranslated = itemView.findViewById(R.id.tvTranslated);
                btnDelete = itemView.findViewById(R.id.btnDelete);
            }
        }
    }
}