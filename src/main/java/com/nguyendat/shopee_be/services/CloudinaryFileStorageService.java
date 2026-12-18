package com.nguyendat.shopee_be.services;

import org.apache.commons.io.FilenameUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Lưu ảnh lên Cloudinary (FILE_STORAGE_TYPE=cloudinary).
 * Mỗi ảnh có một public_id, ví dụ "products/{id sản phẩm}/{uuid}" (không có đuôi file).
 * Luồng: ký yêu cầu bằng API secret → gửi lên Cloudinary → database chỉ lưu đường dẫn ảnh.
 */
@Service
@ConditionalOnProperty(name = "file.storage.type", havingValue = "cloudinary")
public class CloudinaryFileStorageService implements FileStorageService {

    private static final String API_URL = "https://api.cloudinary.com/v1_1/";
    private static final String DELIVERY_URL = "https://res.cloudinary.com/";

    private final RestClient restClient;
    private final String cloudName;
    private final String apiKey;
    private final String apiSecret;

    public CloudinaryFileStorageService(
            RestClient.Builder restClientBuilder,
            @Value("${cloudinary.cloud-name}") String cloudName,
            @Value("${cloudinary.api-key}") String apiKey,
            @Value("${cloudinary.api-secret}") String apiSecret) {
        if (cloudName.isBlank() || apiKey.isBlank() || apiSecret.isBlank()) {
            throw new IllegalStateException("Chưa cấu hình Cloudinary. Điền CLOUDINARY_CLOUD_NAME, "
                    + "CLOUDINARY_API_KEY và CLOUDINARY_API_SECRET trong file .env");
        }
        this.restClient = restClientBuilder.build();
        this.cloudName = cloudName;
        this.apiKey = apiKey;
        this.apiSecret = apiSecret;
    }

    @Override
    public String uploadFile(MultipartFile file, String subDirectory) throws IOException {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("File is empty");
        }

        String extension = FilenameUtils.getExtension(file.getOriginalFilename());
        String fileName = UUID.randomUUID() + (extension.isEmpty() ? "" : "." + extension);

        Map<String, String> params = new TreeMap<>();
        params.put("public_id", toPublicId(fileName, subDirectory));
        if (subDirectory != null) {
            params.put("asset_folder", subDirectory); // thư mục hiện trong trang quản lý Cloudinary
        }

        MultiValueMap<String, Object> body = signedBody(params);
        body.add("file", new ByteArrayResource(file.getBytes()) {
            @Override
            public String getFilename() {
                return fileName; // phải có tên file thì phần này mới được gửi dạng file
            }
        });

        try {
            send("upload", body);
        } catch (RestClientException e) {
            throw new IOException("Không tải được ảnh lên Cloudinary: " + e.getMessage(), e);
        }
        return subDirectory != null ? subDirectory + "/" + fileName : fileName;
    }

    @Override
    public List<String> uploadFiles(List<MultipartFile> files, String subDirectory) throws IOException {
        List<String> uploadedFiles = new ArrayList<>();
        for (MultipartFile file : files) {
            if (!file.isEmpty()) {
                uploadedFiles.add(uploadFile(file, subDirectory));
            }
        }
        return uploadedFiles;
    }

    @Override
    public boolean deleteFile(String fileName, String subDirectory) {
        Map<String, String> params = new TreeMap<>();
        params.put("public_id", toPublicId(fileName, subDirectory));
        params.put("invalidate", "true"); // xóa cả bản lưu tạm trên CDN
        try {
            Map<?, ?> response = send("destroy", signedBody(params));
            return response != null && "ok".equals(response.get("result"));
        } catch (RestClientException e) {
            return false;
        }
    }

    @Override
    public Path getFilePath(String fileName, String subDirectory) {
        // Ảnh nằm trên mạng nên chỉ trả về đường dẫn tượng trưng
        return Paths.get(toPublicId(fileName, subDirectory));
    }

    @Override
    public boolean fileExists(String fileName, String subDirectory) {
        try {
            restClient.head().uri(getFileUrl(fileName, subDirectory)).retrieve().toBodilessEntity();
            return true;
        } catch (RestClientException e) {
            return false;
        }
    }

    @Override
    public String getFileUrl(String fileName, String subDirectory) {
        String path = subDirectory != null ? subDirectory + "/" + fileName : fileName;
        return DELIVERY_URL + cloudName + "/image/upload/v1/" + path;
    }

    private Map<?, ?> send(String action, MultiValueMap<String, Object> body) {
        return restClient.post()
                .uri(API_URL + cloudName + "/image/" + action)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(Map.class);
    }

    // Cloudinary nhận biết ảnh bằng public_id, không gồm đuôi file
    private String toPublicId(String fileName, String subDirectory) {
        String name = FilenameUtils.removeExtension(fileName);
        return subDirectory != null ? subDirectory + "/" + name : name;
    }

    private MultiValueMap<String, Object> signedBody(Map<String, String> params) {
        params.put("timestamp", String.valueOf(Instant.now().getEpochSecond()));

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        params.forEach(body::add);
        body.add("api_key", apiKey);
        body.add("signature", sign(params, apiSecret));
        return body;
    }

    /** Chữ ký = SHA-1 của "a=1&b=2" (xếp theo tên) nối với API secret. Secret không bao giờ được gửi đi. */
    static String sign(Map<String, String> params, String apiSecret) {
        String toSign = new TreeMap<>(params).entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining("&"));
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1")
                    .digest((toSign + apiSecret).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // Java luôn có sẵn SHA-1
        }
    }
}
