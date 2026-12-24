package com.buzzup.post;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Component
public class MediaStorage {
    public record Media(String url, String id, String type) {}
    // empty defaults: the app still starts without Cloudinary, only uploads are refused
    @Value("${CLOUDINARY_CLOUD_NAME:}") String cloud;
    @Value("${CLOUDINARY_API_KEY:}") String key;
    @Value("${CLOUDINARY_API_SECRET:}") String secret;
    private final RestClient http = RestClient.create();

    public Media upload(MultipartFile file) {
        String type = switch (String.valueOf(file.getContentType())) {
            case "image/jpeg", "image/png", "image/webp" -> "image";
            case "video/mp4" -> "video";
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a JPG, PNG, WebP or MP4 file");
        };
        if (type.equals("image") && file.getSize() > 10_000_000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Images must be under 10 MB");
        if (cloud.isBlank() || key.isBlank() || secret.isBlank())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Uploads are not configured yet");
        String time = String.valueOf(System.currentTimeMillis() / 1000);
        var body = form(time, "timestamp=" + time);
        body.add("file", file.getResource());
        var result = call(type, "upload", body);
        return new Media((String) result.get("secure_url"), (String) result.get("public_id"), type);
    }

    public void delete(String type, String id) {
        String time = String.valueOf(System.currentTimeMillis() / 1000);
        var body = form(time, "public_id=" + id + "&timestamp=" + time);
        body.add("public_id", id);
        call(type, "destroy", body);
    }

    private LinkedMultiValueMap<String, Object> form(String time, String signed) {
        var body = new LinkedMultiValueMap<String, Object>();
        body.add("api_key", key);
        body.add("timestamp", time);
        try {
            body.add("signature", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest((signed + secret).getBytes())));
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        return body;
    }

    private Map<?, ?> call(String type, String action, Object body) {
        return http.post().uri("https://api.cloudinary.com/v1_1/{cloud}/{type}/{action}", cloud, type, action)
            .contentType(MediaType.MULTIPART_FORM_DATA).body(body).retrieve().body(Map.class);
    }
}
