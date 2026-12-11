package com.kainazi.one.shipping;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/courier-configurations")
public class CourierConfigController {

    private final CourierConfigService courierConfigs;

    public CourierConfigController(CourierConfigService courierConfigs) {
        this.courierConfigs = courierConfigs;
    }

    @GetMapping
    public List<ShippingDtos.CourierConfigResponse> list() {
        return courierConfigs.list();
    }

    @GetMapping("/{id}")
    public ShippingDtos.CourierConfigResponse get(@PathVariable UUID id) {
        return courierConfigs.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('OWNER')")
    public ShippingDtos.CourierConfigResponse create(@Valid @RequestBody ShippingDtos.CreateCourierConfigRequest request) {
        return courierConfigs.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('OWNER')")
    public ShippingDtos.CourierConfigResponse update(
            @PathVariable UUID id, @Valid @RequestBody ShippingDtos.UpdateCourierConfigRequest request) {
        return courierConfigs.update(id, request);
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('OWNER')")
    public ShippingDtos.CourierConfigResponse deactivate(@PathVariable UUID id) {
        return courierConfigs.deactivate(id);
    }
}
