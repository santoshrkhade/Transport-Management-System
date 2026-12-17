package com.tms.Repository;

import com.tms.Entity.Route;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RouteRepository extends JpaRepository<Route, Long>, JpaSpecificationExecutor<Route> {
    boolean existsByOriginIgnoreCaseAndDestinationIgnoreCase(String origin, String destination);

    boolean existsByOriginIgnoreCaseAndDestinationIgnoreCaseAndRouteIdNot(String origin, String destination, Long routeId);
}
