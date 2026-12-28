package com.samehgoba.hakawy.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.GZIPInputStream;

public final class Http {

    public static final String UA = "Hakawy/1.0 (Android; +https://github.com/SAMEHGOBA)";

    private Http() {
    }

    public static String getString(String url) throws IOException {
        return getString(url, 8 * 1024 * 1024);
    }

    public static String getString(String url, int maxBytes) throws IOException {
        return new String(getBytes(url, maxBytes), "UTF-8");
    }

    public static byte[] getBytes(String url, int maxBytes) throws IOException {
        HttpURLConnection c = open(url);
        try {
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code + " for " + url);
            }
            InputStream in = c.getInputStream();
            String enc = c.getContentEncoding();
            if (enc != null && enc.toLowerCase().contains("gzip")) {
                in = new GZIPInputStream(in);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            int total = 0;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                total += n;
                if (total > maxBytes) {
                    break;
                }
            }
            in.close();
            return out.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    public static String contentType(String url) throws IOException {
        HttpURLConnection c = open(url);
        try {
            String ct = c.getContentType();
            return ct == null ? "" : ct;
        } finally {
            c.disconnect();
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept-Encoding", "gzip");
        return c;
    }
}
