package com.gonggugonggu.address.controller;

import com.gonggugonggu.address.dto.AddressRequest;
import com.gonggugonggu.address.dto.AddressResponse;
import com.gonggugonggu.address.dto.AddressUpdateRequest;
import com.gonggugonggu.address.service.AddressService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/me/addresses")
public class AddressController {
    private final AddressService service;

    public AddressController(AddressService service) {
        this.service = service;
    }

    @GetMapping
    public List<AddressResponse> list(Authentication authentication) {
        return service.list(authentication.getName());
    }

    @PostMapping
    public ResponseEntity<AddressResponse> create(Authentication authentication,
                                                  @Valid @RequestBody AddressRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(authentication.getName(), request));
    }

    @PatchMapping("/{addressId}")
    public AddressResponse update(Authentication authentication, @PathVariable Long addressId,
                                  @Valid @RequestBody AddressUpdateRequest request) {
        return service.update(authentication.getName(), addressId, request);
    }

    @DeleteMapping("/{addressId}")
    public ResponseEntity<Void> delete(Authentication authentication, @PathVariable Long addressId) {
        service.delete(authentication.getName(), addressId);
        return ResponseEntity.noContent().build();
    }
}
