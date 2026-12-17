package com.tms.ServiceImpl;

import com.tms.DTO.RouteRequest;
import com.tms.DTO.RouteResponse;
import com.tms.Entity.Route;
import com.tms.Exception.DuplicateResourceException;
import com.tms.Exception.ResourceNotFoundException;
import com.tms.Repository.RouteRepository;
import com.tms.Service.RouteService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RouteServiceImpl implements RouteService {

    private final RouteRepository routeRepository;

    @Override
    @Transactional
    public RouteResponse createRoute(RouteRequest request) {
        String origin = request.origin().trim();
        String destination = request.destination().trim();
        if (routeRepository.existsByOriginIgnoreCaseAndDestinationIgnoreCase(origin, destination)) {
            throw new DuplicateResourceException("Route already exists: " + origin + " -> " + destination);
        }
        Route route = Route.builder()
                .origin(origin)
                .destination(destination)
                .distanceKm(request.distanceKm())
                .active(request.active() == null || request.active())
                .build();
        return toResponse(routeRepository.save(route));
    }

    @Override
    @Transactional
    public RouteResponse updateRoute(Long routeId, RouteRequest request) {
        Route route = findRouteOrThrow(routeId);
        String origin = request.origin().trim();
        String destination = request.destination().trim();
        if (routeRepository.existsByOriginIgnoreCaseAndDestinationIgnoreCaseAndRouteIdNot(origin, destination, routeId)) {
            throw new DuplicateResourceException("Route already exists: " + origin + " -> " + destination);
        }
        route.setOrigin(origin);
        route.setDestination(destination);
        route.setDistanceKm(request.distanceKm());
        if (request.active() != null) {
            route.setActive(request.active());
        }
        return toResponse(routeRepository.save(route));
    }

    @Override
    public RouteResponse getRouteById(Long routeId) {
        return toResponse(findRouteOrThrow(routeId));
    }

    @Override
    public Page<RouteResponse> searchRoutes(String origin, String destination, Boolean active, Pageable pageable) {
        Specification<Route> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (StringUtils.hasText(origin)) {
                predicates.add(cb.like(cb.lower(root.get("origin")), "%" + origin.trim().toLowerCase() + "%"));
            }
            if (StringUtils.hasText(destination)) {
                predicates.add(cb.like(cb.lower(root.get("destination")), "%" + destination.trim().toLowerCase() + "%"));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return routeRepository.findAll(spec, pageable).map(this::toResponse);
    }

    @Override
    @Transactional
    public void deleteRoute(Long routeId) {
        Route route = findRouteOrThrow(routeId);
        try {
            routeRepository.delete(route);
            routeRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("Route is used by delivery memos and cannot be deleted. Mark it inactive instead.");
        }
    }

    private Route findRouteOrThrow(Long routeId) {
        return routeRepository.findById(routeId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found with id: " + routeId));
    }

    private RouteResponse toResponse(Route route) {
        return new RouteResponse(
                route.getRouteId(),
                route.getOrigin(),
                route.getDestination(),
                route.getDistanceKm(),
                route.isActive(),
                route.getCreatedAt(),
                route.getUpdatedAt()
        );
    }
}
