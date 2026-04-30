package com.hrms.master.controller;

import com.hrms.master.dto.CreateTenantRequest;
import com.hrms.master.dto.TenantResponse;
import com.hrms.master.service.TenantOnboardingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping({"/tenants", "/api/tenants"})
@RequiredArgsConstructor
public class TenantController {

    private final TenantOnboardingService tenantOnboardingService;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<TenantResponse> createTenant(@Valid @RequestBody CreateTenantRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tenantOnboardingService.onboardTenant(request));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<TenantResponse> createTenantWithLogo(
            @Valid @ModelAttribute CreateTenantRequest request,
            @RequestPart(name = "logo", required = false) MultipartFile logo
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tenantOnboardingService.onboardTenant(request, logo));
    }
}
