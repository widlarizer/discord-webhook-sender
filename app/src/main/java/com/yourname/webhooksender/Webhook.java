package com.yourname.webhooksender;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

final class Webhook {
    private Webhook() {}

    static int postJson(String url, String json) throws IOException {
        byte[] body = utf8(json);
        HttpURLConnection c = open(url, "application/json; charset=utf-8");
        try {
            c.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = c.getOutputStream()) { out.write(body); }
            return c.getResponseCode();
        } finally {
            c.disconnect();
        }
    }

    static int postFile(String url, String json, String name, String type, InputStream file) throws IOException {
        String boundary = UUID.randomUUID().toString();
        HttpURLConnection c = open(url, "multipart/form-data; boundary=" + boundary);
        try {
            c.setChunkedStreamingMode(0);
            try (OutputStream out = c.getOutputStream()) {
                out.write(utf8(partHeader(boundary, "name=\"payload_json\"", "application/json")));
                out.write(utf8(json + "\r\n"));
                out.write(utf8(partHeader(boundary,
                        "name=\"files[0]\"; filename=\"" + escape(name) + "\"", type)));
                copy(file, out);
                out.write(utf8("\r\n--" + boundary + "--\r\n"));
            }
            return c.getResponseCode();
        } finally {
            c.disconnect();
        }
    }

    private static HttpURLConnection open(String url, String contentType) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(10_000);
        c.setReadTimeout(15_000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", contentType);
        return c;
    }

    private static String partHeader(String boundary, String disposition, String type) {
        return "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; " + disposition + "\r\n"
                + "Content-Type: " + type + "\r\n\r\n";
    }

    private static String escape(String name) {
        return name.replace("\"", "%22").replace("\r", "%0D").replace("\n", "%0A");
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[16 * 1024];
        for (int n; (n = in.read(buffer)) != -1; ) out.write(buffer, 0, n);
    }

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
