package com.pipe3d.controller;

import com.pipe3d.entity.FaultPoint;
import com.pipe3d.service.FaultLocationService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/query")
@RequiredArgsConstructor
public class FaultQueryController {

    private final FaultLocationService faultLocationService;

    @Data
    public static class PressureLocateRequest {
        private Long pipeId;
        private double[] pressureReadings;
    }

    @PostMapping
    public ResponseEntity<FaultLocationService.FaultQueryResult> queryFaults(
            @RequestBody FaultLocationService.FaultQueryRequest request) {
        return ResponseEntity.ok(faultLocationService.queryFaultPoints(request));
    }

    @GetMapping
    public ResponseEntity<FaultLocationService.FaultQueryResult> queryFaultsGet(
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double height,
            @RequestParam(required = false) Double searchRadius,
            @RequestParam(required = false) String faultType,
            @RequestParam(required = false) String faultLevel,
            @RequestParam(required = false) String pipeCode) {

        FaultLocationService.FaultQueryRequest request = new FaultLocationService.FaultQueryRequest();
        request.setLongitude(longitude);
        request.setLatitude(latitude);
        request.setHeight(height);
        request.setSearchRadius(searchRadius);
        request.setFaultType(faultType);
        request.setFaultLevel(faultLevel);
        request.setPipeCode(pipeCode);

        return ResponseEntity.ok(faultLocationService.queryFaultPoints(request));
    }

    @GetMapping("/all")
    public ResponseEntity<List<FaultPoint>> getAllFaults() {
        return ResponseEntity.ok(faultLocationService.getAllFaults());
    }

    @GetMapping("/{id}")
    public ResponseEntity<FaultPoint> getFaultById(@PathVariable Long id) {
        return faultLocationService.getFaultById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/create")
    public ResponseEntity<FaultPoint> createFault(@RequestBody FaultLocationService.FaultCreationRequest request) {
        return ResponseEntity.ok(faultLocationService.createFaultPoint(request));
    }

    @PostMapping("/locate-by-pressure")
    public ResponseEntity<FaultLocationService.FaultQueryResult> locateFaultByPressure(
            @RequestBody PressureLocateRequest request) {
        return ResponseEntity.ok(faultLocationService.locateFaultByPressure(
                request.getPipeId(),
                request.getPressureReadings()
        ));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteFault(@PathVariable Long id) {
        faultLocationService.deleteFault(id);
        return ResponseEntity.ok().build();
    }
}
