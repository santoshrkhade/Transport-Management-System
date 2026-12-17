package com.tms.Service;

import com.tms.DTO.RouteRequest;
import com.tms.DTO.RouteResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface RouteService {
    RouteResponse createRoute(RouteRequest request);
    RouteResponse updateRoute(Long routeId, RouteRequest request);
    RouteResponse getRouteById(Long routeId);
    Page<RouteResponse> searchRoutes(String origin, String destination, Boolean active, Pageable pageable);
    void deleteRoute(Long routeId);
}
