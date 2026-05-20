package com.example.safewalk_;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/**
 * LoginActivity — Firebase email/password sign-in screen.
 *
 * Flow:
 *  • If a user is already signed in when this activity starts, we skip
 *    straight to MainActivity (no flicker).
 *  • "Sign in" authenticates with Firebase Auth.
 *  • "Register" creates a new account then goes to MainActivity.
 *  • Errors (wrong password, no network, etc.) are shown as a Toast.
 */
public class LoginActivity extends AppCompatActivity {

    private EditText    etEmail, etPassword;
    private Button      btnSignIn, btnRegister;
    private ProgressBar progressBar;
    private TextView    tvForgotPassword;

    private FirebaseAuth auth;

    // ─────────────────────────────────────────────────────────────────────────
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        auth = FirebaseAuth.getInstance();

        // Skip login if user is already signed in
        FirebaseUser current = auth.getCurrentUser();
        if (current != null) {
            goToMain();

        }

        setContentView(R.layout.activity_login);

        etEmail          = findViewById(R.id.etEmail);
        etPassword       = findViewById(R.id.etPassword);
        btnSignIn        = findViewById(R.id.btnSignIn);
        btnRegister      = findViewById(R.id.btnRegister);
        progressBar      = findViewById(R.id.progressBar);
        tvForgotPassword = findViewById(R.id.tvForgotPassword);

        btnSignIn.setOnClickListener(v -> signIn());
        btnRegister.setOnClickListener(v -> register());

        tvForgotPassword.setOnClickListener(v -> sendPasswordReset());

    }

    // ── Sign In ───────────────────────────────────────────────────────────────

    private void signIn() {
        String email    = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString();

        if (!validate(email, password)) return;

        setLoading(true);
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> {
                    setLoading(false);
                    goToMain();
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Toast.makeText(this, "Sign-in failed: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
    }

    // ── Register ──────────────────────────────────────────────────────────────

    // ── Register ──────────────────────────────────────────────────────────────

    private void register() {
        startActivity(new Intent(this, SignUpActivity.class));
    }

    private void sendPasswordReset() {
        String email = etEmail.getText() != null
                ? etEmail.getText().toString().trim()
                : "";

        if (TextUtils.isEmpty(email)) {
            etEmail.setError("Enter your email first");
            etEmail.requestFocus();
            Toast.makeText(this, "Enter your email first.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Enter a valid email address");
            etEmail.requestFocus();
            return;
        }

        setLoading(true);
        tvForgotPassword.setEnabled(false);
        auth.sendPasswordResetEmail(email)
                .addOnSuccessListener(unused -> {
                    setLoading(false);
                    tvForgotPassword.setEnabled(true);
                    Toast.makeText(this,
                            "Password reset email sent to " + email,
                            Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    tvForgotPassword.setEnabled(true);
                    Toast.makeText(this,
                            "Password reset failed: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private boolean validate(String email, String password) {
        if (TextUtils.isEmpty(email)) {
            etEmail.setError("Email is required");
            etEmail.requestFocus();
            return false;
        }
        if (TextUtils.isEmpty(password)) {
            etPassword.setError("Password is required");
            etPassword.requestFocus();
            return false;
        }
        if (password.length() < 6) {
            etPassword.setError("Password must be at least 6 characters");
            etPassword.requestFocus();
            return false;
        }
        return true;
    }

    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnSignIn.setEnabled(!loading);
        btnRegister.setEnabled(!loading);
        tvForgotPassword.setEnabled(!loading);
    }

    private void goToMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
