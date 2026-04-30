package com.hrms.master.service;

import com.hrms.common.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class TenantLogoStorageService {

    private static final String LOGO_URL_PATH_PREFIX = "/uploads/tenant-logos/";
    private static final long MAX_LOGO_SIZE_BYTES = 2L * 1024L * 1024L;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/webp",
            "image/svg+xml"
    );
    private static final Map<String, String> EXTENSIONS_BY_CONTENT_TYPE = Map.of(
            "image/png", "png",
            "image/jpeg", "jpg",
            "image/webp", "webp",
            "image/svg+xml", "svg"
    );

    private final Path uploadDirectory;
    private final String publicBaseUrl;

    public TenantLogoStorageService(
            @Value("${app.uploads.tenant-logo-dir:uploads/tenant-logos}") String uploadDirectory,
            @Value("${app.public-base-url:}") String publicBaseUrl
    ) {
        this.uploadDirectory = Path.of(uploadDirectory).toAbsolutePath().normalize();
        this.publicBaseUrl = trimTrailingSlash(publicBaseUrl);
    }

    public String storeLogo(UUID tenantId, MultipartFile logo) {
        if (logo == null || logo.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tenant logo is required");
        }
        validateLogo(logo);

        String contentType = normalizeContentType(logo.getContentType());
        String extension = EXTENSIONS_BY_CONTENT_TYPE.get(contentType);
        String fileName = tenantId + "-" + UUID.randomUUID() + "." + extension;
        Path target = uploadDirectory.resolve(fileName).normalize();

        try {
            Files.createDirectories(uploadDirectory);
            if (!target.startsWith(uploadDirectory)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid tenant logo path");
            }
            Files.copy(logo.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to store tenant logo");
        }

        return LOGO_URL_PATH_PREFIX + fileName;
    }

    public String toPublicLogoUrl(String logoUrl) {
        if (logoUrl == null || logoUrl.isBlank()) {
            return null;
        }

        String logoPath = extractLogoPath(logoUrl);
        if (!logoPath.startsWith(LOGO_URL_PATH_PREFIX)) {
            return logoPath;
        }
        if (publicBaseUrl.isBlank()) {
            return logoPath;
        }
        return publicBaseUrl + logoPath;
    }

    public void validateLogo(MultipartFile logo) {
        if (logo == null || logo.isEmpty()) {
            return;
        }

        String contentType = normalizeContentType(logo.getContentType());
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tenant logo must be PNG, JPEG, WEBP, or SVG");
        }

        if (logo.getSize() > MAX_LOGO_SIZE_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tenant logo must be 2MB or smaller");
        }
    }

    public void deleteLogoQuietly(String logoUrl) {
        if (logoUrl == null || logoUrl.isBlank()) {
            return;
        }

        String logoPath = extractLogoPath(logoUrl);
        if (!logoPath.startsWith(LOGO_URL_PATH_PREFIX)) {
            return;
        }

        String fileName = logoPath.substring(LOGO_URL_PATH_PREFIX.length());
        Path target = uploadDirectory.resolve(fileName).normalize();
        if (!target.startsWith(uploadDirectory)) {
            return;
        }

        try {
            Files.deleteIfExists(target);
        } catch (IOException ignored) {
            // Best-effort cleanup only; DB state should not fail because an old file could not be removed.
        }
    }

    private String normalizeContentType(String contentType) {
        return contentType == null ? "" : contentType.trim().toLowerCase(Locale.ROOT);
    }

    private String extractLogoPath(String logoUrl) {
        int markerIndex = logoUrl.indexOf(LOGO_URL_PATH_PREFIX);
        if (markerIndex < 0) {
            return logoUrl;
        }
        return logoUrl.substring(markerIndex);
    }

    private String trimTrailingSlash(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
