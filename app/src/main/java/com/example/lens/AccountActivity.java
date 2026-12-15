package com.example.lens;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;

public class AccountActivity extends AppCompatActivity {

    private TextView tvAccountEmail, tvAccountRole;
    private EditText etCurrentPassword, etNewPassword, etConfirmNewPassword;
    private Button btnUpdatePassword, btnAccountLogout, btnDeleteAccount, btnAccountBack;
    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_account);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        FirebaseUser currentUser = mAuth.getCurrentUser();

        if (currentUser == null) {
            goToLogin();
            return;
        }

        tvAccountEmail = findViewById(R.id.tvAccountEmail);
        tvAccountRole = findViewById(R.id.tvAccountRole);
        etCurrentPassword = findViewById(R.id.etCurrentPassword);
        etNewPassword = findViewById(R.id.etNewPassword);
        etConfirmNewPassword = findViewById(R.id.etConfirmNewPassword);
        btnUpdatePassword = findViewById(R.id.btnUpdatePassword);
        btnAccountLogout = findViewById(R.id.btnAccountLogout);
        btnDeleteAccount = findViewById(R.id.btnDeleteAccount);
        btnAccountBack = findViewById(R.id.btnAccountBack);

        tvAccountEmail.setText(currentUser.getEmail());
        loadUserRole(currentUser);

        btnUpdatePassword.setOnClickListener(v -> changePassword(currentUser));

        btnAccountLogout.setOnClickListener(v -> {
            mAuth.signOut();
            goToLogin();
        });

        btnDeleteAccount.setOnClickListener(v -> showDeleteAccountDialog(currentUser));

        btnAccountBack.setOnClickListener(v -> finish());
    }

    private String getUserDocKey(FirebaseUser user) {
        if (user == null) return "";
        if (user.getEmail() != null && !user.getEmail().isEmpty()) {
            return user.getEmail().toLowerCase().trim();
        }
        return user.getUid();
    }

    private void loadUserRole(FirebaseUser user) {
        String emailKey = getUserDocKey(user);
        String uidKey = user.getUid();

        if (emailKey.isEmpty()) {
            tvAccountRole.setText("Role: User");
            return;
        }

        db.collection("account").document(emailKey).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists() && documentSnapshot.getString("role") != null) {
                        displayRole(documentSnapshot.getString("role"));
                    } else if (!emailKey.equals(uidKey)) {
                        fetchRoleByUid(uidKey);
                    } else {
                        tvAccountRole.setText("Role: User");
                    }
                })
                .addOnFailureListener(e -> {
                    if (!emailKey.equals(uidKey)) {
                        fetchRoleByUid(uidKey);
                    } else {
                        tvAccountRole.setText("Role: User");
                    }
                });
    }

    private void fetchRoleByUid(String uid) {
        db.collection("account").document(uid).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists() && documentSnapshot.getString("role") != null) {
                        displayRole(documentSnapshot.getString("role"));
                    } else {
                        tvAccountRole.setText("Role: User");
                    }
                })
                .addOnFailureListener(e -> tvAccountRole.setText("Role: User"));
    }

    private void displayRole(String role) {
        String cleanRole = role.trim();
        if (!cleanRole.isEmpty()) {
            tvAccountRole.setText("Role: " + cleanRole.substring(0, 1).toUpperCase() + cleanRole.substring(1).toLowerCase());
        } else {
            tvAccountRole.setText("Role: User");
        }
    }

    private void changePassword(FirebaseUser user) {
        String currentPassword = etCurrentPassword.getText() != null ? etCurrentPassword.getText().toString().trim() : "";
        String newPassword = etNewPassword.getText() != null ? etNewPassword.getText().toString().trim() : "";
        String confirmNewPassword = etConfirmNewPassword.getText() != null ? etConfirmNewPassword.getText().toString().trim() : "";

        if (TextUtils.isEmpty(currentPassword)) {
            etCurrentPassword.setError("Current password is required");
            etCurrentPassword.requestFocus();
            return;
        }

        if (newPassword.length() < 6) {
            etNewPassword.setError("New password must be at least 6 characters");
            etNewPassword.requestFocus();
            return;
        }

        if (!newPassword.equals(confirmNewPassword)) {
            etConfirmNewPassword.setError("New passwords do not match");
            etConfirmNewPassword.requestFocus();
            return;
        }

        if (user.getEmail() == null) {
            Toast.makeText(this, "Unable to verify user email", Toast.LENGTH_SHORT).show();
            return;
        }

        AuthCredential credential = EmailAuthProvider.getCredential(user.getEmail(), currentPassword);
        user.reauthenticate(credential)
                .addOnSuccessListener(unused -> user.updatePassword(newPassword)
                        .addOnSuccessListener(unused1 -> {
                            Toast.makeText(this, "Password updated successfully!", Toast.LENGTH_SHORT).show();
                            etCurrentPassword.setText("");
                            etNewPassword.setText("");
                            etConfirmNewPassword.setText("");
                        })
                        .addOnFailureListener(e ->
                                Toast.makeText(this, "Failed to update password: " + e.getMessage(), Toast.LENGTH_LONG).show()))
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Current password is incorrect", Toast.LENGTH_LONG).show());
    }

    private void showDeleteAccountDialog(FirebaseUser user) {
        EditText passwordInput = new EditText(this);
        passwordInput.setHint("Enter your password to confirm");
        passwordInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        new AlertDialog.Builder(this)
                .setTitle("Delete Account")
                .setMessage("This action is permanent and cannot be undone. Enter your password to delete your account.")
                .setView(passwordInput)
                .setPositiveButton("Delete", (dialog, which) -> {
                    String password = passwordInput.getText().toString().trim();
                    if (TextUtils.isEmpty(password)) {
                        Toast.makeText(this, "Password is required to delete account", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    deleteUserAccount(user, password);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteUserAccount(FirebaseUser user, String password) {
        if (user.getEmail() == null) {
            Toast.makeText(this, "Unable to verify user email", Toast.LENGTH_SHORT).show();
            return;
        }

        String userKey = getUserDocKey(user);
        AuthCredential credential = EmailAuthProvider.getCredential(user.getEmail(), password);

        user.reauthenticate(credential)
                .addOnSuccessListener(unused -> db.collection("account").document(userKey).collection("translations").get()
                        .addOnCompleteListener(transTask -> {
                            WriteBatch batch = db.batch();
                            if (transTask.isSuccessful() && transTask.getResult() != null) {
                                for (DocumentSnapshot doc : transTask.getResult()) {
                                    batch.delete(doc.getReference());
                                }
                            }
                            batch.delete(db.collection("account").document(userKey));
                            batch.commit().addOnCompleteListener(commitTask -> user.delete()
                                    .addOnSuccessListener(unused1 -> {
                                        Toast.makeText(this, "Account deleted successfully", Toast.LENGTH_SHORT).show();
                                        goToLogin();
                                    })
                                    .addOnFailureListener(e ->
                                            Toast.makeText(this, "Failed to delete account: " + e.getMessage(), Toast.LENGTH_LONG).show()));
                        }))
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Incorrect password", Toast.LENGTH_LONG).show());
    }

    private void goToLogin() {
        Intent intent = new Intent(AccountActivity.this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}