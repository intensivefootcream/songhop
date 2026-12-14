package app.songhop;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Tiny HTTP helper on top of HttpURLConnection (part of Android and of plain Java).
 * Every request goes straight from the device to the music service: there is no
 * SongHop server in between.
 */
final class Http {
    static final String BROWSER_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/131.0 Safari/537.36";
    private static final int MAX_BYTES = 3 * 1024 * 1024;

    static final class Response {
        int code;
        String url;   // final URL after redirects
        String body;
    }

    private Http() {}

    static String get(String url) throws IOException {
        Response r = request("GET", url, null, null, true);
        if (r.code >= 400) throw new IOException("HTTP " + r.code + " from " + host(url));
        return r.body;
    }

    /** Follows redirects by hand so the final URL is known (short links). */
    static Response request(String method, String url, String body,
                            Map<String, String> headers, boolean follow) throws IOException {
        String current = url;
        for (int hop = 0; hop < 8; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(current).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            c.setRequestMethod(method);
            c.setRequestProperty("User-Agent", BROWSER_UA);
            c.setRequestProperty("Accept-Language", "en");
            if (headers != null) {
                for (Map.Entry<String, String> h : headers.entrySet()) {
                    c.setRequestProperty(h.getKey(), h.getValue());
                }
            }
            if (body != null) {
                c.setDoOutput(true);
                byte[] b = body.getBytes(StandardCharsets.UTF_8);
                c.setFixedLengthStreamingMode(b.length);
                try (OutputStream os = c.getOutputStream()) {
                    os.write(b);
                }
            }
            int code = c.getResponseCode();
            String loc = c.getHeaderField("Location");
            if (follow && code >= 300 && code < 400 && loc != null) {
                current = new URL(new URL(current), loc).toString();
                c.disconnect();
                continue;
            }
            Response r = new Response();
            r.code = code;
            r.url = current;
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            r.body = in == null ? "" : read(in);
            c.disconnect();
            return r;
        }
        throw new IOException("Too many redirects");
    }

    private static String read(InputStream in) throws IOException {
        try (InputStream is = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > MAX_BYTES) break;
            }
            return out.toString("UTF-8");
        }
    }

    static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    /** Encoding for path segments: spaces as %20, never "+". */
    static String encPath(String s) {
        return enc(s).replace("+", "%20");
    }

    static String host(String url) {
        try {
            return new URL(url).getHost();
        } catch (Exception e) {
            return "?";
        }
    }
}
