package com.samehgoba.hakawy.update;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

import androidx.core.content.FileProvider;

import com.samehgoba.hakawy.BuildConfig;
import com.samehgoba.hakawy.net.Http;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The in-app updater. It reads the versionCode and the SHA-256 from the release body itself,
 * downloads the APK, hashes the bytes it actually got, and refuses to install anything that does
 * not match - including a release that carries no hash line at all.
 */
public final class Updater {

    public static final String REPO = "SAMEHGOBA/hakawy";
    public static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    public static final String RELEASES_PAGE = "https://github.com/" + REPO + "/releases/latest";

    /** versionCode: 7 or version code 7 */
    public static final Pattern VERSION_CODE =
            Pattern.compile("(?i)version\\s*code\\D{0,10}(\\d{1,9})");
    /** SHA-256: <64 hex>, also accepts sha256: / SHA256 - */
    public static final Pattern SHA256 =
            Pattern.compile("(?i)sha-?256\\s*[:：]?\\s*([a-f0-9]{64})");

    public enum Failure {NONE, NO_HASH, MISMATCH, DOWNLOAD, NETWORK}

    public static class Release {
        public int versionCode;
        public String versionName;
        public String body;
        public String apkUrl;
        public String sha256;
        public String htmlUrl;
        public long size;
    }

    public static class DownloadResult {
        public File file;
        public Failure failure = Failure.NONE;
    }

    private Updater() {
    }

    /** Returns null when there is nothing newer - silence is the correct answer. */
    public static Release check() throws Exception {
        String json = Http.getString(API, 1024 * 1024);
        JSONObject o = new JSONObject(json);
        Release r = new Release();
        r.versionName = o.optString("tag_name", "");
        r.body = o.optString("body", "");
        r.htmlUrl = o.optString("html_url", RELEASES_PAGE);
        r.versionCode = readVersionCode(r.body);
        r.sha256 = readSha256(r.body);
        JSONArray assets = o.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.optJSONObject(i);
                if (a == null) {
                    continue;
                }
                String name = a.optString("name", "");
                String url = a.optString("browser_download_url", "");
                if (name.toLowerCase(Locale.US).endsWith(".apk") && !url.isEmpty()) {
                    r.apkUrl = url;
                    r.size = a.optLong("size", 0);
                    break;
                }
            }
        }
        if (r.versionCode == 0 && !r.versionName.isEmpty()) {
            r.versionCode = versionCodeFromTag(r.versionName);
        }
        if (r.versionCode <= BuildConfig.VERSION_CODE) {
            return null;
        }
        return r;
    }

    public static int readVersionCode(String body) {
        if (body == null) {
            return 0;
        }
        Matcher m = VERSION_CODE.matcher(body);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    public static String readSha256(String body) {
        if (body == null) {
            return null;
        }
        Matcher m = SHA256.matcher(body);
        return m.find() ? m.group(1).toLowerCase(Locale.US) : null;
    }

    /**
     * v1.2.3 -> 10203. A two-part tag (v1.1) is read as 1.1.0 rather than returning 0, because a
     * zero here would silently switch updates off instead of failing loudly.
     */
    static int versionCodeFromTag(String tag) {
        Matcher m = Pattern.compile("v?(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?").matcher(tag == null ? "" : tag.trim());
        if (!m.find()) {
            return 0;
        }
        int major = Integer.parseInt(m.group(1));
        int minor = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        int patch = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        return major * 10000 + minor * 100 + patch;
    }

    public static DownloadResult download(Context context, Release release) {
        DownloadResult result = new DownloadResult();
        if (release.sha256 == null) {
            result.failure = Failure.NO_HASH;
            return result;
        }
        File dir = new File(context.getCacheDir(), "updates");
        if (!dir.exists() && !dir.mkdirs()) {
            result.failure = Failure.DOWNLOAD;
            return result;
        }
        File out = new File(dir, "hakawy-" + release.versionCode + ".apk");
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(release.apkUrl).openConnection();
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(20000);
            c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", Http.UA);
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) {
                result.failure = Failure.DOWNLOAD;
                return result;
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            InputStream in = c.getInputStream();
            FileOutputStream fos = new FileOutputStream(out);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                fos.write(buf, 0, n);
                digest.update(buf, 0, n);
            }
            fos.close();
            in.close();

            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) {
                hex.append(String.format(Locale.US, "%02x", b));
            }
            String actual = hex.toString();
            if (!actual.equals(release.sha256)) {
                // A file that is not the published file is deleted, not kept around.
                out.delete();
                result.failure = Failure.MISMATCH;
                return result;
            }
            result.file = out;
            return result;
        } catch (Exception e) {
            out.delete();
            result.failure = Failure.DOWNLOAD;
            return result;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    /** Hands a verified file to the system installer. Nothing else may call this. */
    public static void install(Context context, File apk) {
        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".files", apk);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 26) {
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        }
        context.startActivity(i);
    }
}
