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
import com.samehgoba.hakawy.data.Backup;
import com.samehgoba.hakawy.data.Export;
import com.samehgoba.hakawy.update.UpdateCheck;
import com.samehgoba.hakawy.update.Updater;

import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class SettingsFragment extends Fragment {

    private static final String DEV_URL = "https://facebook.com/samehgoba";

    private static final int REQ_TREE = 41;
    private static final int REQ_BACKUP = 51;
    private static final int REQ_RESTORE = 52;
    private static final int REQ_EXPORT = 53;
    /** Google Drive's own storage provider root, so the picker opens at the top of his Drive. */
    private static final String DRIVE_ROOT = "content://com.google.android.apps.docs.storage/root";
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
        setupBackup(v);
        setupUpdate(v);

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

    private void setupBackup(View v) {
        v.findViewById(R.id.backup_now).setOnClickListener(x -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, "hakawy-settings.json");
            i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, android.net.Uri.parse(DRIVE_ROOT));
            try {
                startActivityForResult(i, REQ_BACKUP);
            } catch (Exception e) {
                i.removeExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI);
                startActivityForResult(i, REQ_BACKUP);
            }
        });
        v.findViewById(R.id.restore_now).setOnClickListener(x -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, android.net.Uri.parse(DRIVE_ROOT));
            try {
                startActivityForResult(i, REQ_RESTORE);
            } catch (Exception e) {
                i.removeExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI);
                startActivityForResult(i, REQ_RESTORE);
            }
        });
        v.findViewById(R.id.open_drive).setOnClickListener(x -> openDrive());
        v.findViewById(R.id.export_now).setOnClickListener(x -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/zip");
            i.putExtra(Intent.EXTRA_TITLE, "hakawy-export.zip");
            i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, android.net.Uri.parse(DRIVE_ROOT));
            try {
                startActivityForResult(i, REQ_EXPORT);
            } catch (Exception e) {
                i.removeExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI);
                startActivityForResult(i, REQ_EXPORT);
            }
        });
    }

    private void openDrive() {
        Intent app = getActivity() == null ? null : getActivity().getPackageManager()
                .getLaunchIntentForPackage("com.google.android.apps.docs");
        if (app != null) {
            app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(app);
            return;
        }
        try {
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://drive.google.com"));
            web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(web);
        } catch (Exception e) {
            Ui.toast(requireContext(), getString(R.string.drive_not_installed));
        }
    }

    private void setupUpdate(View v) {
        final TextView last = v.findViewById(R.id.update_last);
        showLastCheck(last);
        v.findViewById(R.id.check_update).setOnClickListener(x -> {
            Ui.toast(requireContext(), getString(R.string.update_checking));
            UpdateCheck.run(requireContext(), true, release -> {
                if (!isAdded()) {
                    return;
                }
                showLastCheck(last);
                if (release == null) {
                    Ui.toast(requireContext(), getString(R.string.up_to_date));
                } else {
                    Ui.toast(requireContext(), getString(R.string.update_available, release.versionName));
                    if (getActivity() instanceof MainActivity) {
                        ((MainActivity) getActivity()).showUpdateFromSettings(release);
                    }
                }
            });
        });
    }

    private void showLastCheck(TextView last) {
        long when = Prefs.lastUpdateCheck();
        if (when == 0) {
            last.setText(R.string.last_check_never);
            return;
        }
        String stamp = new SimpleDateFormat("d MMM HH:mm", new Locale("ar", "EG")).format(new Date(when));
        String found = Prefs.lastUpdateResult();
        String what = found == null || found.isEmpty() ? getString(R.string.last_check_none) : found;
        last.setText(getString(R.string.last_check_line, stamp, what));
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

    private void writeBackup(Uri uri) {
        try (OutputStream out = requireContext().getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) {
                throw new java.io.IOException("no stream");
            }
            Backup.write(out);
            Ui.toast(requireContext(), getString(R.string.backup_done));
        } catch (Exception e) {
            Ui.toast(requireContext(), getString(R.string.backup_failed));
        }
    }

    private void writeExport(Uri uri) {
        try (OutputStream out = requireContext().getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) {
                throw new java.io.IOException("no stream");
            }
            Export.writeZip(requireContext(), out);
            Ui.toast(requireContext(), getString(R.string.export_done));
        } catch (Exception e) {
            Ui.toast(requireContext(), getString(R.string.export_failed));
        }
    }

    private void readBackup(final Uri uri) {
        String json;
        try (InputStream in = requireContext().getContentResolver().openInputStream(uri)) {
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                buf.write(b, 0, n);
            }
            json = buf.toString("UTF-8");
        } catch (Exception e) {
            Ui.toast(requireContext(), getString(R.string.restore_failed));
            return;
        }
        // Parse first, ask second. Nothing is applied or cleared until the file is understood.
        final Backup.ImportResult preview;
        try {
            preview = Backup.apply(json);
        } catch (Backup.ImportError e) {
            Ui.toast(requireContext(), getString(R.string.restore_failed));
            return;
        }
        Ui.toast(requireContext(), getString(R.string.restore_report, preview.applied, preview.unknown));
        Backup.applyNightMode(requireContext());
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_BACKUP && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            writeBackup(data.getData());
            return;
        }
        if (requestCode == REQ_RESTORE && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            readBackup(data.getData());
            return;
        }
        if (requestCode == REQ_EXPORT && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            writeExport(data.getData());
            return;
        }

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
