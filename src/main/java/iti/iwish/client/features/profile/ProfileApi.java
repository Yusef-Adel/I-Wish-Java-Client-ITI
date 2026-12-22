package iti.iwish.client.features.profile;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Iterator;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

/** Session-scoped profile operations and bounded photo normalization. */
public final class ProfileApi {
    private final ApiClient http;
    private final ClientSession session;
    public ProfileApi(ApiClient http, ClientSession session) { this.http = http; this.session = session; }

    public CompletableFuture<Profile> get() { return request("/api/me/profile", "GET", null, 200).thenApply(ProfileApi::profile); }
    public CompletableFuture<Profile> save(String displayName, String phone, String birthDate) {
        JsonObject json = new JsonObject(); json.addProperty("displayName", displayName);
        json.addProperty("phone", phone);
        json.addProperty("birthDate", birthDate);
        return request("/api/me/profile", "PUT", json.toString(), 200).thenApply(ProfileApi::profile);
    }
    public CompletableFuture<byte[]> photo() {
        return request("/api/me/profile/photo", "GET", null, 200).thenApply(body -> {
            try {
                JsonObject obj = JsonParser.parseString(body).getAsJsonObject();
                String type = requiredString(obj, "contentType");
                if (!type.equals("image/jpeg") && !type.equals("image/png")) throw new IllegalArgumentException();
                String data = requiredString(obj, "data");
                if (data.length() > 60000) throw new IllegalArgumentException();
                byte[] bytes = Base64.getDecoder().decode(data);
                if (bytes.length == 0 || bytes.length > 45000) throw new IllegalArgumentException();
                validatePhoto(bytes, type);
                return bytes;
            } catch (RuntimeException | IOException ex) { throw unexpected(); }
        });
    }
    public CompletableFuture<Void> upload(Path path) {
        var current = requireSession();
        return CompletableFuture.supplyAsync(() -> {
            try { return normalizePhoto(path); }
            catch (IOException ex) { throw new IllegalArgumentException("Could not read that photo.", ex); }
        }).thenCompose(bytes -> {
            JsonObject json = new JsonObject(); json.addProperty("contentType", "image/jpeg");
            json.addProperty("data", Base64.getEncoder().encodeToString(bytes));
            if (session.revision() != current.revision()) throw new CancellationException("Session changed.");
            return request("/api/me/profile/photo", "PUT", json.toString(), 204, current).thenApply(ignored -> null);
        });
    }
    public CompletableFuture<Void> removePhoto() {
        return request("/api/me/profile/photo", "DELETE", null, 204).thenApply(ignored -> null);
    }
    public CompletableFuture<Void> changePassword(String currentPassword, String newPassword) {
        var current = requireSession();
        JsonObject json = new JsonObject(); json.addProperty("currentPassword", currentPassword);
        json.addProperty("newPassword", newPassword);
        return request("/api/me/profile/password", "POST", json.toString(), 204, current).thenApply(ignored -> {
            session.clearIfToken(current.serverUrl(), current.token()); return null;
        });
    }
    private CompletableFuture<String> request(String path, String method, String json, int expected) {
        return request(path, method, json, expected, requireSession());
    }
    private ClientSession.Snapshot requireSession() {
        return session.snapshot().orElseThrow(() -> new ApiException(401, "UNAUTHENTICATED", "Sign in again to continue."));
    }
    private CompletableFuture<String> request(String path, String method, String json, int expected,
            ClientSession.Snapshot current) {
        if (session.revision() != current.revision()) return CompletableFuture.failedFuture(new CancellationException("Session changed."));
        return http.request(current.serverUrl(), path, method, json, current.token(), null).thenApply(response -> {
            if (session.revision() != current.revision()) throw new CancellationException("Session changed.");
            if (response.statusCode() == 401) session.clearIfToken(current.serverUrl(), current.token());
            if (response.statusCode() != expected) throw ApiException.fromResponse(response);
            if (session.revision() != current.revision()) throw new CancellationException("Session changed.");
            return response.body();
        });
    }
    private static Profile profile(String body) {
        try {
            JsonObject obj = JsonParser.parseString(body).getAsJsonObject();
            return new Profile(requiredString(obj,"id"), requiredString(obj,"username"), requiredString(obj,"email"),
                requiredString(obj,"displayName"), nullableString(obj,"phone"), nullableString(obj,"birthDate"),
                obj.get("hasPhoto").getAsBoolean(), count(obj,"wishCount"), count(obj,"friendCount"),
                count(obj,"giftsChippedInCount"));
        } catch (RuntimeException ex) { throw unexpected(); }
    }
    private static String requiredString(JsonObject obj, String key) {
        var value = obj.get(key); if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) throw new IllegalArgumentException();
        return value.getAsString();
    }
    private static String nullableString(JsonObject obj, String key) {
        var value = obj.get(key); return value == null || value.isJsonNull() ? null : requiredString(obj,key);
    }
    private static long count(JsonObject obj, String key) {
        long value = obj.get(key).getAsLong(); if (value < 0) throw new IllegalArgumentException(); return value;
    }
    private static ApiException unexpected() { return new ApiException(502,"UNEXPECTED_RESPONSE","The server returned an invalid profile response."); }

    private static void validatePhoto(byte[] bytes, String type) throws IOException {
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (stream == null) throw new IllegalArgumentException();
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException();
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
                if (!format.equals(type.equals("image/png") ? "png" : "jpeg")) throw new IllegalArgumentException();
                reader.setInput(stream, true, true);
                if (reader.getWidth(0) < 1 || reader.getWidth(0) > 512
                        || reader.getHeight(0) < 1 || reader.getHeight(0) > 512) throw new IllegalArgumentException();
            } finally { reader.dispose(); }
        }
    }

    public static byte[] normalizePhoto(Path path) throws IOException {
        if (!Files.isRegularFile(path) || Files.size(path) < 1 || Files.size(path) > 8L*1024*1024)
            throw new IllegalArgumentException("Choose a JPEG or PNG under 8 MiB.");
        byte[] source;
        try (var input = Files.newInputStream(path)) { source = input.readNBytes(8*1024*1024+1); }
        if (source.length == 0 || source.length > 8*1024*1024) {
            throw new IllegalArgumentException("Choose a JPEG or PNG under 8 MiB.");
        }
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            if (stream == null) throw new IllegalArgumentException("Choose a valid JPEG or PNG.");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException("Choose a valid JPEG or PNG.");
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
                if (!format.equals("jpeg") && !format.equals("png")) throw new IllegalArgumentException("Choose a JPEG or PNG.");
                reader.setInput(stream, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 8192 || height > 8192 || (long)width*height > 16_000_000)
                    throw new IllegalArgumentException("Photo dimensions are too large.");
                BufferedImage input = reader.read(0);
                double scale = Math.min(1.0, Math.min(256.0/width, 256.0/height));
                int w = Math.max(1,(int)Math.round(width*scale)), h = Math.max(1,(int)Math.round(height*scale));
                BufferedImage output = new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = output.createGraphics();
                try {
                    graphics.setColor(java.awt.Color.WHITE); graphics.fillRect(0,0,w,h);
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    graphics.drawImage(input,0,0,w,h,null);
                } finally { graphics.dispose(); }
                Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
                ImageWriter writer = writers.next();
                try {
                    for (float quality : new float[]{0.88f,0.75f,0.60f,0.45f,0.30f}) {
                        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                        try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
                            writer.setOutput(out); ImageWriteParam params = writer.getDefaultWriteParam();
                            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT); params.setCompressionQuality(quality);
                            writer.write(null,new IIOImage(output,null,null),params); writer.reset();
                        }
                        if (bytes.size() <= 45000) return bytes.toByteArray();
                    }
                } finally { writer.dispose(); }
                throw new IllegalArgumentException("Photo could not fit the upload limit.");
            } finally { reader.dispose(); }
        }
    }
}
