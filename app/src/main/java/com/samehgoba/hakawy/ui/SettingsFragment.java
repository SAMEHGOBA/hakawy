package com.samehgoba.hakawy.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioGroup;
import android.net.Uri;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;

import com.samehgoba.hakawy.BuildConfig;
import com.samehgoba.hakawy.R;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.samehgoba.hakawy.util.Prefs;

public class SettingsFragment extends Fragment {

    private static final String DEV_URL = "https://facebook.com/samehgoba";

    private static final int REQ_TREE = 41;
    private TextView folderLabel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        RadioGroup group = v.findViewById(R.id.theme_group);
        int theme = Prefs.theme();
        if (theme == Prefs.THEME_DARK) {
            group.check(R.id.theme_dark);
        } else if (theme == Prefs.THEME_LIGHT) {
            group.check(R.id.theme_light);
        } else {
            group.check(R.id.theme_system);
        }
        group.setOnCheckedChangeListener((g, id) -> {
            int mode = Prefs.THEME_SYSTEM;
            if (id == R.id.theme_dark) {
                mode = Prefs.THEME_DARK;
            } else if (id == R.id.theme_light) {
                mode = Prefs.THEME_LIGHT;
            }
            Prefs.setTheme(mode);
            AppCompatDelegate.setDefaultNightMode(Prefs.nightMode());
        });

        setupDownloads(v);

        TextView version = v.findViewById(R.id.about_version);
        version.setText(getString(R.string.about_version, BuildConfig.VERSION_NAME));

        v.findViewById(R.id.about_developer).setOnClickListener(x -> {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(DEV_URL));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception e) {
                Ui.toast(requireContext(), getString(R.string.error_generic));
            }
        });
    }

    private void setupDownloads(View v) {
        RadioGroup group = v.findViewById(R.id.dl_group);
        folderLabel = v.findViewById(R.id.dl_folder_label);
        TextView hint = v.findViewById(R.id.dl_hint);
        MaterialSwitch wifi = v.findViewById(R.id.dl_wifi);

        int mode = Prefs.downloadMode();
        group.check(mode == Prefs.DL_FOLDER ? R.id.dl_folder : R.id.dl_app);
        hint.setText(mode == Prefs.DL_FOLDER ? R.string.download_location_folder_hint : R.string.download_location_app_hint);
        folderLabel.setText(folderState());
        wifi.setChecked(Prefs.wifiOnly());

        group.setOnCheckedChangeListener((g, id) -> {
            if (id == R.id.dl_folder) {
                if (Prefs.downloadTree() == null) {
                    pickFolder();
                    group.check(R.id.dl_app);
                    return;
                }
                Prefs.setDownloadMode(Prefs.DL_FOLDER);
                hint.setText(R.string.download_location_folder_hint);
            } else {
                Prefs.setDownloadMode(Prefs.DL_APP);
                hint.setText(R.string.download_location_app_hint);
            }
        });

        wifi.setOnCheckedChangeListener((b, checked) -> Prefs.setWifiOnly(checked));

        v.findViewById(R.id.dl_pick).setOnClickListener(x -> pickFolder());
        v.findViewById(R.id.dl_open).setOnClickListener(x -> openFolder());
    }

    /** A saved folder that no longer has a live grant is named as unavailable, not shown as fine. */
    private String folderState() {
        String tree = Prefs.downloadTree();
        if (tree == null) {
            return getString(R.string.no_folder_picked);
        }
        try {
            for (android.content.UriPermission p : requireContext().getContentResolver().getPersistedUriPermissions()) {
                if (p.getUri().toString().equals(tree) && p.isWritePermission()) {
                    return getString(R.string.picked_folder, tree);
                }
            }
        } catch (Exception ignored) {
        }
        return getString(R.string.folder_grant_lost);
    }

    private void pickFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try {
            startActivityForResult(i, REQ_TREE);
        } catch (Exception e) {
            Ui.toast(requireContext(), getString(R.string.error_generic));
        }
    }

    private void openFolder() {
        String tree = Prefs.downloadTree();
        if (tree == null) {
            Ui.toast(requireContext(), getString(R.string.no_folder_picked));
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(tree));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Ui.toast(requireContext(), getString(R.string.error_generic));
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_TREE && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            Uri tree = data.getData();
            try {
                requireContext().getContentResolver().takePersistableUriPermission(tree,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception ignored) {
            }
            Prefs.setDownloadTree(tree.toString());
            Prefs.setDownloadMode(Prefs.DL_FOLDER);
            if (folderLabel != null) {
                folderLabel.setText(getString(R.string.picked_folder, tree.toString()));
            }
            if (getView() != null) {
                ((RadioGroup) getView().findViewById(R.id.dl_group)).check(R.id.dl_folder);
            }
        }
    }
}
