package com.tms.Controller;

import com.tms.DTO.RouteRequest;
import com.tms.DTO.RouteResponse;
import com.tms.Service.RouteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/routes")
@RequiredArgsConstructor
public class RouteController {

    private final RouteService routeService;

    @PostMapping
    public ResponseEntity<RouteResponse> createRoute(@Valid @RequestBody RouteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(routeService.createRoute(request));
    }

    @PutMapping("/{routeId}")
    public ResponseEntity<RouteResponse> updateRoute(@PathVariable Long routeId, @Valid @RequestBody RouteRequest request) {
        return ResponseEntity.ok(routeService.updateRoute(routeId, request));
    }

    @GetMapping("/{routeId}")
    public ResponseEntity<RouteResponse> getRouteById(@PathVariable Long routeId) {
        return ResponseEntity.ok(routeService.getRouteById(routeId));
    }

    @GetMapping
    public ResponseEntity<Page<RouteResponse>> searchRoutes(
            @RequestParam(required = false) String origin,
            @RequestParam(required = false) String destination,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 10, sort = "origin", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        return ResponseEntity.ok(routeService.searchRoutes(origin, destination, active, pageable));
    }

    @DeleteMapping("/{routeId}")
    public ResponseEntity<Void> deleteRoute(@PathVariable Long routeId) {
        routeService.deleteRoute(routeId);
        return ResponseEntity.noContent().build();
    }
}
