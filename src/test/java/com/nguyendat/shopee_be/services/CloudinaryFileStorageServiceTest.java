package com.nguyendat.shopee_be.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

// Chạy với máy chủ giả, không gọi Cloudinary thật và không cần khóa API
class CloudinaryFileStorageServiceTest {

    private MockRestServiceServer server;
    private CloudinaryFileStorageService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new CloudinaryFileStorageService(builder, "demo", "key123", "secret456");
    }

    @Test
    void sign_matchesCloudinaryDocumentationExample() {
        Map<String, String> params = Map.of(
                "timestamp", "1315060510",
                "public_id", "sample_image",
                "eager", "w_400,h_300,c_pad|w_260,h_200,c_crop");
        assertEquals("bfd09f95f331f558cbd1320e67aa8d488770583e",
                CloudinaryFileStorageService.sign(params, "abcd"));
    }

    @Test
    void uploadFile_sendsSignedFileAndReturnsPath() throws IOException {
        server.expect(requestTo("https://api.cloudinary.com/v1_1/demo/image/upload"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("name=\"file\"; filename=")))
                .andExpect(content().string(containsString("name=\"signature\"")))
                .andExpect(content().string(not(containsString("secret456"))))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        String path = service.uploadFile(new MockMultipartFile("files", "ao.png", "image/png", new byte[]{1}), "products/p1");

        assertTrue(path.matches("products/p1/[0-9a-f-]{36}\\.png"), path);
        server.verify();
    }

    @Test
    void uploadFile_whenRejected_throwsIOException() {
        server.expect(requestTo(containsString("/upload"))).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertThrows(IOException.class, () ->
                service.uploadFile(new MockMultipartFile("files", "ao.png", "image/png", new byte[]{1}), "products/p1"));
    }

    @Test
    void deleteFile_sendsPublicIdWithoutExtension() {
        server.expect(requestTo("https://api.cloudinary.com/v1_1/demo/image/destroy"))
                .andExpect(content().string(containsString("products/p1/abc")))
                .andExpect(content().string(not(containsString("abc.png"))))
                .andRespond(withSuccess("{\"result\":\"ok\"}", MediaType.APPLICATION_JSON));
        assertTrue(service.deleteFile("abc.png", "products/p1"));
    }

    @Test
    void getFileUrl_pointsToCloudinary() {
        assertEquals("https://res.cloudinary.com/demo/image/upload/v1/products/p1/abc.png",
                service.getFileUrl("abc.png", "products/p1"));
    }

    @Test
    void missingKeys_failsWithClearMessage() {
        IllegalStateException e = assertThrows(IllegalStateException.class, () ->
                new CloudinaryFileStorageService(RestClient.builder(), "demo", "", ""));
        assertTrue(e.getMessage().contains("CLOUDINARY_API_KEY"));
    }
}
