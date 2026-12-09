package com.thiru.smartbackup;

import android.Manifest;
import android.accounts.Account;
import android.accounts.AccountManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.android.gms.auth.UserRecoverableAuthException;
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential;
import com.google.api.client.http.ByteArrayContent;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.drive.Drive;
import com.google.api.services.drive.model.About;
import com.google.api.services.drive.model.File;
import com.google.api.services.drive.model.FileList;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String TAG          = "SmartBackup";
    private static final String DRIVE_SCOPE  =
            "https://www.googleapis.com/auth/drive.file";
    private static final String FOLDER_NAME  = "SmartBackup";
    private static final String ACCOUNT_TYPE = "com.google";
    private static final int    REQUEST_AUTH      = 200;
    private static final int    STORAGE_PERMISSION = 500;

    // =========================
    // UI
    // =========================

    private Button       loadAccountsButton;
    private Button       btnRegisterPerson;
    private Button       btnViewPeople;
    private TextView     uploadStatus;
    private ProgressBar  uploadProgress;
    private LinearLayout accountsContainer;

    // =========================
    // ACCOUNTS
    // =========================

    private final List<Account>      selectedAccounts    = new ArrayList<>();
    private final Map<String, Drive> driveServices       = new HashMap<>();
    private final List<Account>      pendingAuthAccounts = new ArrayList<>();
    private Account                  pendingConsentAccount = null;

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    // =========================
    // PERMISSION LAUNCHER
    // =========================

    private final ActivityResultLauncher<String> permissionLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestPermission(),
                    granted -> {
                        if (granted) {
                            loadGoogleAccounts();
                        } else {
                            Toast.makeText(this,
                                    "Permission needed to read accounts",
                                    Toast.LENGTH_LONG).show();
                        }
                    });

    // =========================
    // ONCREATE
    // =========================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        initClickListeners();
        requestStorageAndStartService();

        Log.d(TAG, "✅ SmartBackup initialized");
    }

    // =========================
    // INIT VIEWS
    // =========================

    private void initViews() {
        loadAccountsButton = findViewById(R.id.loadAccountsButton);
        btnRegisterPerson  = findViewById(R.id.btnRegisterPerson);
        btnViewPeople      = findViewById(R.id.btnViewPeople);
        uploadStatus       = findViewById(R.id.uploadStatus);
        uploadProgress     = findViewById(R.id.uploadProgress);
        accountsContainer  = findViewById(R.id.accountsContainer);

        uploadProgress.setVisibility(View.GONE);
    }

    // =========================
    // INIT CLICK LISTENERS
    // =========================

    private void initClickListeners() {
        loadAccountsButton.setOnClickListener(
                v -> checkPermissionAndLoad());
        btnRegisterPerson.setOnClickListener(
                v -> openRegisterPerson());
        btnViewPeople.setOnClickListener(
                v -> openViewPeople());
    }

    // =========================
    // REQUEST STORAGE + START SERVICE
    // =========================

    private void requestStorageAndStartService() {

        String permission = Build.VERSION.SDK_INT
                >= Build.VERSION_CODES.TIRAMISU
                ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE;

        if (ContextCompat.checkSelfPermission(
                this, permission)
                == PackageManager.PERMISSION_GRANTED) {
            startPhotoDetectorService();
        } else {
            ActivityCompat.requestPermissions(
                    this,
                    new String[]{permission},
                    STORAGE_PERMISSION);
        }
    }

    // =========================
    // PERMISSION RESULT
    // =========================

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode, permissions, grantResults);

        boolean granted = grantResults.length > 0
                && grantResults[0]
                == PackageManager.PERMISSION_GRANTED;

        if (requestCode == STORAGE_PERMISSION) {
            if (granted) {
                startPhotoDetectorService();
            } else {
                uploadStatus.setText(
                        "⚠️ Storage permission needed for auto backup");
            }
        }
    }

    // =========================
    // START SERVICE
    // =========================

    private void startPhotoDetectorService() {
        Intent i = new Intent(
                this, PhotoDetectorService.class);
        startForegroundService(i);
        Log.d(TAG, "✅ PhotoDetectorService started");
    }

    // =========================
    // CHECK ACCOUNTS PERMISSION
    // =========================

    private void checkPermissionAndLoad() {
        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.GET_ACCOUNTS)
                == PackageManager.PERMISSION_GRANTED) {
            showAccountPicker();
        } else {
            permissionLauncher.launch(
                    Manifest.permission.GET_ACCOUNTS);
        }
    }

    // =========================
    // SHOW ACCOUNT PICKER
    // Shows all device accounts
    // User taps to add each one
    // =========================
// =========================
// SHOW ACCOUNT PICKER
// Shows ALL Google accounts on device
// Including ones never used with app
// =========================

    private void showAccountPicker() {

        // ✅ This gets ALL Google accounts
        // not just ones used with this app
        AccountManager am =
                AccountManager.get(this);

        // Get ALL account types
        Account[] googleAccounts =
                am.getAccountsByType("com.google");

        // Also check for Gmail accounts
        // Some devices store them differently
        Account[] gmailAccounts =
                am.getAccountsByType("com.google.work");

        // Merge both lists
        List<Account> allAccounts = new ArrayList<>();

        for (Account a : googleAccounts) {
            allAccounts.add(a);
        }

        for (Account a : gmailAccounts) {
            // Avoid duplicates
            boolean exists = false;
            for (Account existing : allAccounts) {
                if (existing.name.equals(a.name)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) allAccounts.add(a);
        }

        if (allAccounts.isEmpty()) {
            Toast.makeText(this,
                    "No Google accounts found on device",
                    Toast.LENGTH_LONG).show();
            return;
        }

        Log.d(TAG, "Total accounts found: "
                + allAccounts.size());

        // Build display list
        // Show all — mark already added ones
        String[] displayNames =
                new String[allAccounts.size()];

        for (int i = 0; i < allAccounts.size(); i++) {

            String email = allAccounts.get(i).name;
            boolean alreadyAdded = false;

            for (Account added : selectedAccounts) {
                if (added.name.equals(email)) {
                    alreadyAdded = true;
                    break;
                }
            }

            // Mark already added accounts
            displayNames[i] = alreadyAdded
                    ? "✅ " + email + " (added)"
                    : email;
        }

        List<Account> finalList = allAccounts;

        new android.app.AlertDialog.Builder(this)
                .setTitle("Select Google Account")
                .setItems(displayNames,
                        (dialog, which) -> {

                            Account selected =
                                    finalList.get(which);

                            // Check if already added
                            for (Account existing
                                    : selectedAccounts) {
                                if (existing.name.equals(
                                        selected.name)) {
                                    Toast.makeText(this,
                                                    "Already added",
                                                    Toast.LENGTH_SHORT)
                                            .show();
                                    return;
                                }
                            }

                            // Add this account
                            addAccountCard(selected);
                            authorizeAccount(selected);

                            Log.d(TAG, "Added: "
                                    + selected.name);
                        })
                .setNegativeButton("Cancel", null)
                .show();
    }
// =========================
    // LOAD ALL ACCOUNTS
    // Called after permission granted
    // =========================

    private void loadGoogleAccounts() {
        showAccountPicker();
    }

    // =========================
    // ADD ACCOUNT CARD
    // Clean professional card UI
    // =========================

    private void addAccountCard(Account account) {

        selectedAccounts.add(account);
        pendingAuthAccounts.add(account);

        // Outer card
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setPadding(20, 20, 20, 20);
        card.setGravity(android.view.Gravity.CENTER_VERTICAL);

        // Card background
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable
                        .GradientDrawable();
        bg.setColor(0xFFF8F9FF);
        bg.setCornerRadius(12);
        bg.setStroke(1,
                Color.parseColor("#E5E7EB"));
        card.setBackground(bg);

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, 0, 0, 12);
        card.setLayoutParams(cardParams);

        // Avatar circle
        TextView avatar = new TextView(this);
        String initial = account.name
                .substring(0, 1).toUpperCase();
        avatar.setText(initial);
        avatar.setTextSize(18);
        avatar.setTextColor(Color.WHITE);
        avatar.setGravity(android.view.Gravity.CENTER);
        avatar.setTypeface(
                null, android.graphics.Typeface.BOLD);

        android.graphics.drawable.GradientDrawable circle =
                new android.graphics.drawable
                        .GradientDrawable();
        circle.setShape(
                android.graphics.drawable
                        .GradientDrawable.OVAL);
        circle.setColor(0xFF4285F4);

        LinearLayout.LayoutParams avatarParams =
                new LinearLayout.LayoutParams(52, 52);
        avatar.setLayoutParams(avatarParams);
        avatar.setBackground(circle);

        // Info section
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoParams =
                new LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f);
        infoParams.setMargins(16, 0, 0, 0);
        info.setLayoutParams(infoParams);

        // Email text
        TextView emailText = new TextView(this);
        emailText.setText(account.name);
        emailText.setTextSize(14);
        emailText.setTextColor(
                Color.parseColor("#1A1A2E"));
        emailText.setTypeface(
                null, android.graphics.Typeface.BOLD);

        // Status text
        TextView statusText = new TextView(this);
        statusText.setText("⏳ Connecting...");
        statusText.setTextSize(12);
        statusText.setTextColor(
                Color.parseColor("#6B7280"));
        statusText.setTag("storage_" + account.name);

        info.addView(emailText);
        info.addView(statusText);

        // Remove button
        TextView removeBtn = new TextView(this);
        removeBtn.setText("✕");
        removeBtn.setTextSize(16);
        removeBtn.setTextColor(
                Color.parseColor("#9CA3AF"));
        removeBtn.setPadding(12, 8, 4, 8);
        removeBtn.setOnClickListener(v ->
                removeAccount(account, card));

        card.addView(avatar);
        card.addView(info);
        card.addView(removeBtn);

        accountsContainer.addView(card);
    }

    // =========================
    // REMOVE ACCOUNT
    // =========================

    private void removeAccount(
            Account account,
            LinearLayout card) {

        selectedAccounts.remove(account);
        driveServices.remove(account.name);
        pendingAuthAccounts.remove(account);
        accountsContainer.removeView(card);

        Toast.makeText(this,
                "Removed: " + account.name,
                Toast.LENGTH_SHORT).show();

        Log.d(TAG, "Removed account: "
                + account.name);
    }

    // =========================
    // AUTHORIZE NEXT ACCOUNT
    // =========================

    private void authorizeNextPendingAccount() {
        if (pendingAuthAccounts.isEmpty()) return;
        authorizeAccount(
                pendingAuthAccounts.get(0));
    }

    // =========================
    // AUTHORIZE SINGLE ACCOUNT
    // =========================

    private void authorizeAccount(Account account) {

        updateStorageText(account.name,
                "🔐 Authorizing...");

        executor.execute(() -> {
            try {
                String token = GoogleAuthUtil.getToken(
                        this,
                        account,
                        "oauth2:" + DRIVE_SCOPE);

                Log.d(TAG, "✅ Token: " + account.name);

                GoogleAccountCredential credential =
                        GoogleAccountCredential.usingOAuth2(
                                this,
                                Collections.singleton(
                                        DRIVE_SCOPE));
                credential.setSelectedAccount(account);

                Drive drive = new Drive.Builder(
                        new NetHttpTransport(),
                        GsonFactory.getDefaultInstance(),
                        credential)
                        .setApplicationName("SmartBackup")
                        .build();

                driveServices.put(account.name, drive);
                pendingAuthAccounts.remove(account);

                fetchStorageInfo(account.name, drive);

            } catch (UserRecoverableAuthException e) {

                Log.w(TAG, "Consent needed: "
                        + account.name);
                pendingConsentAccount = account;

                runOnUiThread(() -> {
                    updateStorageText(account.name,
                            "⚠️ Approval needed");
                    Toast.makeText(this,
                            "Please allow Drive access for:\n"
                                    + account.name,
                            Toast.LENGTH_LONG).show();
                    startActivityForResult(
                            e.getIntent(), REQUEST_AUTH);
                });

            } catch (Exception e) {
                Log.e(TAG, "Auth failed: "
                        + account.name
                        + " | " + e.getMessage());
                pendingAuthAccounts.remove(account);
                updateStorageText(account.name,
                        "❌ Connection failed");
            }
        });
    }

    // =========================
    // FETCH STORAGE INFO
    // =========================

    private void fetchStorageInfo(
            String email, Drive drive) {

        executor.execute(() -> {
            try {
                About about = drive.about()
                        .get()
                        .setFields("storageQuota")
                        .execute();

                long total =
                        about.getStorageQuota().getLimit();
                long used  =
                        about.getStorageQuota().getUsage();
                long free  = total - used;

                String info = "✅ "
                        + formatSize(free) + " free  •  "
                        + formatSize(used) + " used";

                runOnUiThread(() ->
                        updateStorageText(email, info));

            } catch (Exception e) {
                Log.e(TAG, "Storage failed: "
                        + email + " | " + e.getMessage());
                updateStorageText(email,
                        "⚠️ Could not fetch storage");
            }
        });
    }

    // =========================
    // UPDATE STORAGE TEXT
    // =========================

    private void updateStorageText(
            String email, String text) {
        runOnUiThread(() -> {
            TextView tv = accountsContainer
                    .findViewWithTag("storage_" + email);
            if (tv != null) tv.setText(text);
        });
    }

    // =========================
    // FORMAT SIZE
    // =========================

    private String formatSize(long bytes) {
        if (bytes <= 0) return "0 MB";
        double gb = bytes / (1024.0 * 1024.0 * 1024.0);
        if (gb >= 1) return String.format("%.1f GB", gb);
        double mb = bytes / (1024.0 * 1024.0);
        return String.format("%.0f MB", mb);
    }

    // =========================
    // GET OR CREATE FOLDER
    // =========================

    private String getOrCreateFolder(
            Drive drive,
            String folderName) throws Exception {

        String query =
                "mimeType='application/vnd.google-apps.folder'"
                        + " and name='" + folderName + "'"
                        + " and trashed=false";

        FileList result = drive.files().list()
                .setQ(query)
                .setFields("files(id, name)")
                .execute();

        List<File> folders = result.getFiles();

        if (folders != null && !folders.isEmpty()) {
            return folders.get(0).getId();
        }

        File meta = new File();
        meta.setName(folderName);
        meta.setMimeType(
                "application/vnd.google-apps.folder");

        File folder = drive.files()
                .create(meta)
                .setFields("id")
                .execute();

        return folder.getId();
    }

    // =========================
    // OPEN REGISTER PERSON
    // =========================

    private void openRegisterPerson() {

        if (selectedAccounts.isEmpty()) {
            Toast.makeText(this,
                    "Please add a Google account first",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        ArrayList<String> emails = new ArrayList<>();
        for (Account account : selectedAccounts) {
            emails.add(account.name);
        }

        Intent intent = new Intent(
                this, RegisterPersonActivity.class);
        intent.putStringArrayListExtra(
                "accountEmails", emails);
        startActivity(intent);
    }

    // =========================
    // OPEN VIEW PEOPLE
    // =========================

    private void openViewPeople() {
        startActivity(new Intent(
                this, PeopleListActivity.class));
    }

    // =========================
    // HANDLE ACTIVITY RESULT
    // =========================

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data) {

        super.onActivityResult(
                requestCode, resultCode, data);

        if (requestCode == REQUEST_AUTH) {
            if (resultCode == RESULT_OK) {
                if (pendingConsentAccount != null) {
                    Account retry =
                            pendingConsentAccount;
                    pendingConsentAccount = null;
                    authorizeAccount(retry);
                }
            } else {
                if (pendingConsentAccount != null) {
                    updateStorageText(
                            pendingConsentAccount.name,
                            "❌ Access denied");
                    pendingAuthAccounts.remove(
                            pendingConsentAccount);
                    pendingConsentAccount = null;
                }
                authorizeNextPendingAccount();
            }
        }
    }

    // =========================
    // ON DESTROY
    // =========================

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}