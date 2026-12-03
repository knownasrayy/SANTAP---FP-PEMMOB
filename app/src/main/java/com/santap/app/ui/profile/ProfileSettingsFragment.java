package com.santap.app.ui.profile;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.santap.app.R;
import com.santap.app.data.SessionManager;
import com.santap.app.ui.auth.LoginActivity;

import java.util.HashSet;
import java.util.Set;

public class ProfileSettingsFragment extends Fragment {

    private SessionManager sessionManager;
    private TextView tvProfileInitial;
    private TextView tvProfileName;
    private TextView tvProfileEmail;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        sessionManager = new SessionManager(requireContext());

        tvProfileInitial = view.findViewById(R.id.tvProfileInitial);
        tvProfileName = view.findViewById(R.id.tvProfileName);
        tvProfileEmail = view.findViewById(R.id.tvProfileEmail);

        View rowEditUsername = view.findViewById(R.id.rowEditUsername);
        View rowChangeCredentials = view.findViewById(R.id.rowChangeCredentials);
        View rowInitialPrefs = view.findViewById(R.id.rowInitialPrefs);
        View rowSensorPermissions = view.findViewById(R.id.rowSensorPermissions);
        MaterialButton btnLogout = view.findViewById(R.id.btnLogout);

        bindProfileHeader();

        rowEditUsername.setOnClickListener(v -> showEditUsernameDialog());
        rowChangeCredentials.setOnClickListener(v -> showChangeCredentialsDialog());
        rowInitialPrefs.setOnClickListener(v -> showInitialPrefsDialog());
        rowSensorPermissions.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(android.net.Uri.parse("package:" + requireContext().getPackageName()));
            startActivity(intent);
        });

        btnLogout.setOnClickListener(v -> {
            sessionManager.logout();
            Intent intent = new Intent(requireContext(), LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        });
    }

    private void bindProfileHeader() {
        String name = sessionManager.getUserName();
        String email = sessionManager.getUserEmail();
        tvProfileName.setText(name);
        tvProfileEmail.setText(email);
        tvProfileInitial.setText(name.isEmpty() ? "S" : name.substring(0, 1).toUpperCase());
    }

    private AlertDialog createThemedDialog(View dialogView) {
        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(dialogView)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        return dialog;
    }

    private void showEditUsernameDialog() {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_edit_username, null);
        TextInputEditText etUsername = dialogView.findViewById(R.id.etDialogUsername);
        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancelDialog);
        MaterialButton btnSave = dialogView.findViewById(R.id.btnSaveDialog);

        etUsername.setText(sessionManager.getUserName());
        AlertDialog dialog = createThemedDialog(dialogView);

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            String newName = etUsername.getText() != null ? etUsername.getText().toString().trim() : "";
            if (!newName.isEmpty()) {
                sessionManager.updateProfileName(newName);
                bindProfileHeader();
                Toast.makeText(requireContext(), "Username diperbarui", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
            } else {
                Toast.makeText(requireContext(), "Username tidak boleh kosong", Toast.LENGTH_SHORT).show();
            }
        });
        dialog.show();
    }

    private void showChangeCredentialsDialog() {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_change_credentials, null);
        TextInputEditText etEmail = dialogView.findViewById(R.id.etDialogEmail);
        TextInputEditText etPass = dialogView.findViewById(R.id.etDialogPassword);
        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancelDialog);
        MaterialButton btnSave = dialogView.findViewById(R.id.btnSaveDialog);

        etEmail.setText(sessionManager.getUserEmail());
        AlertDialog dialog = createThemedDialog(dialogView);

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            String newEmail = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
            String newPass = etPass.getText() != null ? etPass.getText().toString().trim() : "";
            if (TextUtils.isEmpty(newEmail) || !Patterns.EMAIL_ADDRESS.matcher(newEmail).matches()) {
                Toast.makeText(requireContext(), "Format email tidak valid", Toast.LENGTH_SHORT).show();
                return;
            }
            sessionManager.updateCredentials(newEmail, newPass);
            bindProfileHeader();
            Toast.makeText(requireContext(), "Kredensial akun lokal diperbarui", Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });
        dialog.show();
    }

    private void showInitialPrefsDialog() {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_initial_prefs, null);
        ChipGroup cgPrefs = dialogView.findViewById(R.id.cgDialogInitialPrefs);
        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancelDialog);
        MaterialButton btnSave = dialogView.findViewById(R.id.btnSaveDialog);

        Set<String> saved = new HashSet<>(sessionManager.getInitialPrefs());
        for (int i = 0; i < cgPrefs.getChildCount(); i++) {
            Chip chip = (Chip) cgPrefs.getChildAt(i);
            if (saved.contains(chip.getText().toString())) {
                chip.setChecked(true);
            }
        }

        AlertDialog dialog = createThemedDialog(dialogView);
        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            Set<String> updated = new HashSet<>();
            for (int i = 0; i < cgPrefs.getChildCount(); i++) {
                Chip chip = (Chip) cgPrefs.getChildAt(i);
                if (chip.isChecked()) {
                    updated.add(chip.getText().toString());
                }
            }
            sessionManager.setInitialPrefs(updated);
            Toast.makeText(requireContext(),
                    "Preferensi: " + TextUtils.join(", ", updated), Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });
        dialog.show();
    }
}
