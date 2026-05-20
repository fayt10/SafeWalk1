package com.example.safewalk_;

import android.content.Context;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

public class TokenRepository {

    private static final String TAG = "TokenRepository";

    public static void saveToken(Context context, String token) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            // Not signed in yet — token will be refreshed on next login,
            // call saveToken again from your login success handler
            Log.w(TAG, "No signed-in user; token not saved yet.");
            return;
        }

        FirebaseFirestore.getInstance()
                .collection("users")
                .document(user.getUid())
                .update("fcmToken", token)
                .addOnSuccessListener(v -> Log.d(TAG, "FCM token saved for " + user.getUid()))
                .addOnFailureListener(e -> Log.e(TAG, "Failed to save FCM token", e));
    }
}