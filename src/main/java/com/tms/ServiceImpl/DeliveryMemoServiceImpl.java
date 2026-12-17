package com.tms.ServiceImpl;

import com.tms.DTO.DeliveryMemoRequest;
import com.tms.DTO.DeliveryMemoResponse;
import com.tms.Entity.DeliveryMemo;
import com.tms.Entity.LrMaster;
import com.tms.Entity.MemoStatus;
import com.tms.Entity.Route;
import com.tms.Exception.ResourceNotFoundException;
import com.tms.Repository.DeliveryMemoRepository;
import com.tms.Repository.LrMasterRepository;
import com.tms.Repository.RouteRepository;
import com.tms.Service.DeliveryMemoService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DeliveryMemoServiceImpl implements DeliveryMemoService {

    private final DeliveryMemoRepository deliveryMemoRepository;
    private final RouteRepository routeRepository;
    private final LrMasterRepository lrMasterRepository;

    @Override
    @Transactional
    public DeliveryMemoResponse createMemo(DeliveryMemoRequest request) {
        validateDates(request);
        DeliveryMemo memo = DeliveryMemo.builder()
                .memoDate(request.memoDate())
                .driverName(request.driverName().trim())
                .vehicleId(request.vehicleId().trim().toUpperCase())
                .route(resolveRoute(request.routeId()))
                .status(request.status() != null ? request.status() : MemoStatus.PLANNED)
                .departureDate(request.departureDate())
                .arrivalDate(request.arrivalDate())
                .build();
        return toResponse(deliveryMemoRepository.save(memo));
    }

    @Override
    @Transactional
    public DeliveryMemoResponse updateMemo(Long memoId, DeliveryMemoRequest request) {
        validateDates(request);
        DeliveryMemo memo = findMemoOrThrow(memoId);
        memo.setMemoDate(request.memoDate());
        memo.setDriverName(request.driverName().trim());
        memo.setVehicleId(request.vehicleId().trim().toUpperCase());
        memo.setRoute(resolveRoute(request.routeId()));
        if (request.status() != null) {
            memo.setStatus(request.status());
        }
        memo.setDepartureDate(request.departureDate());
        memo.setArrivalDate(request.arrivalDate());
        return toResponse(deliveryMemoRepository.save(memo));
    }

    @Override
    public DeliveryMemoResponse getMemoById(Long memoId) {
        return toResponse(findMemoOrThrow(memoId));
    }

    @Override
    public Page<DeliveryMemoResponse> searchMemos(
            String driverName,
            String vehicleId,
            LocalDate fromDate,
            LocalDate toDate,
            Pageable pageable
    ) {
        Specification<DeliveryMemo> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (StringUtils.hasText(driverName)) {
                predicates.add(cb.like(cb.lower(root.get("driverName")), "%" + driverName.trim().toLowerCase() + "%"));
            }
            if (StringUtils.hasText(vehicleId)) {
                predicates.add(cb.like(cb.upper(root.get("vehicleId")), "%" + vehicleId.trim().toUpperCase() + "%"));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("memoDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("memoDate"), toDate));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return deliveryMemoRepository.findAll(spec, pageable).map(this::toResponse);
    }

    @Override
    @Transactional
    public void deleteMemo(Long memoId) {
        DeliveryMemo memo = findMemoOrThrow(memoId);
        deliveryMemoRepository.delete(memo);
    }

    @Override
    @Transactional
    public DeliveryMemoResponse attachLrs(Long memoId, List<Long> lrIds) {
        DeliveryMemo memo = findMemoOrThrow(memoId);
        List<Long> distinctIds = lrIds.stream().distinct().toList();
        List<LrMaster> lrs = lrMasterRepository.findAllById(distinctIds);
        if (lrs.size() != distinctIds.size()) {
            List<Long> found = lrs.stream().map(LrMaster::getId).toList();
            List<Long> missing = distinctIds.stream().filter(id -> !found.contains(id)).toList();
            throw new ResourceNotFoundException("LR not found with ids: " + missing);
        }
        lrs.forEach(lr -> lr.setDeliveryMemo(memo));
        lrMasterRepository.saveAll(lrs);
        return toResponse(memo);
    }

    private Route resolveRoute(Long routeId) {
        if (routeId == null) {
            return null;
        }
        Route route = routeRepository.findById(routeId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found with id: " + routeId));
        if (!route.isActive()) {
            throw new IllegalArgumentException("Route is inactive: " + route.getOrigin() + " -> " + route.getDestination());
        }
        return route;
    }

    private void validateDates(DeliveryMemoRequest request) {
        if (request.departureDate() != null && request.arrivalDate() != null
                && request.arrivalDate().isBefore(request.departureDate())) {
            throw new IllegalArgumentException("Arrival date cannot be before departure date");
        }
    }

    private DeliveryMemo findMemoOrThrow(Long memoId) {
        return deliveryMemoRepository.findById(memoId)
                .orElseThrow(() -> new IllegalArgumentException("Delivery memo not found with id: " + memoId));
    }

    private DeliveryMemoResponse toResponse(DeliveryMemo memo) {
        Route route = memo.getRoute();
        return new DeliveryMemoResponse(
                memo.getMemoId(),
                memo.getMemoDate(),
                memo.getDriverName(),
                memo.getVehicleId(),
                route != null ? route.getRouteId() : null,
                route != null ? route.getOrigin() : null,
                route != null ? route.getDestination() : null,
                memo.getStatus(),
                memo.getDepartureDate(),
                memo.getArrivalDate(),
                lrMasterRepository.countByDeliveryMemo_MemoId(memo.getMemoId()),
                memo.getCreatedAt(),
                memo.getUpdatedAt()
        );
    }
}