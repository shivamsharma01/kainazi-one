package com.kainazi.one.channel;

import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/channels")
public class ChannelController {

    private final ChannelConnectionService channelConnectionService;

    public ChannelController(ChannelConnectionService channelConnectionService) {
        this.channelConnectionService = channelConnectionService;
    }

    @GetMapping
    public ChannelDtos.ChannelPageResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return channelConnectionService.list(page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('OWNER')")
    public ChannelDtos.ChannelResponse create(@Valid @RequestBody ChannelDtos.CreateChannelRequest request) {
        return channelConnectionService.create(request);
    }

    @GetMapping("/{id}")
    public ChannelDtos.ChannelResponse get(@PathVariable UUID id) {
        return channelConnectionService.get(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('OWNER')")
    public ChannelDtos.ChannelResponse update(
            @PathVariable UUID id, @Valid @RequestBody ChannelDtos.UpdateChannelRequest request) {
        return channelConnectionService.update(id, request);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('OWNER')")
    public ChannelDtos.ChannelResponse updateStatus(
            @PathVariable UUID id, @Valid @RequestBody ChannelDtos.UpdateChannelStatusRequest request) {
        return channelConnectionService.updateStatus(id, request);
    }
}
