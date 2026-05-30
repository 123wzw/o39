package com.pipe3d.service;

import com.pipe3d.entity.FaultPoint;
import com.pipe3d.entity.PipeNetwork;
import com.pipe3d.repository.FaultPointRepository;
import com.pipe3d.repository.PipeNetworkRepository;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class FaultLocationService {

    private final FaultPointRepository faultPointRepository;
    private final PipeNetworkRepository pipeNetworkRepository;
    private final GeometryFactory geometryFactory = new GeometryFactory();

    @Data
    public static class FaultQueryRequest {
        private Double longitude;
        private Double latitude;
        private Double height;
        private Double searchRadius;
        private String faultType;
        private String faultLevel;
        private String pipeCode;
    }

    @Data
    public static class FaultQueryResult {
        private boolean success;
        private String message;
        private List<FaultPointInfo> faultPoints;
        private List<PipeNetwork> affectedPipes;
        private int totalCount;
    }

    @Data
    public static class FaultPointInfo {
        private Long id;
        private String faultCode;
        private String faultType;
        private String faultLevel;
        private String description;
        private Double longitude;
        private Double latitude;
        private Double height;
        private Long pipeId;
        private String pipeCode;
        private Double distanceFromStart;
        private String status;
        private LocalDateTime reportTime;
        private Double distanceFromQueryPoint;
    }

    @Data
    public static class FaultCreationRequest {
        private Double longitude;
        private Double latitude;
        private Double height;
        private String faultType;
        private String faultLevel;
        private String description;
        private String pipeCode;
    }

    public FaultQueryResult queryFaultPoints(FaultQueryRequest request) {
        FaultQueryResult result = new FaultQueryResult();
        result.setSuccess(true);
        result.setMessage("查询成功");

        List<FaultPoint> faults;

        if (request.getLongitude() != null && request.getLatitude() != null) {
            double radius = request.getSearchRadius() != null ? request.getSearchRadius() : 100.0;
            double height = request.getHeight() != null ? request.getHeight() : 0.0;
            faults = faultPointRepository.findFaultsNearPoint(
                request.getLongitude(),
                request.getLatitude(),
                height,
                radius
            );
        } else if (request.getPipeCode() != null) {
            Optional<PipeNetwork> pipe = pipeNetworkRepository.findByPipeCode(request.getPipeCode());
            faults = pipe.map(pipeNetwork -> faultPointRepository.findByPipeId(pipeNetwork.getId()))
                    .orElseGet(ArrayList::new);
        } else {
            faults = faultPointRepository.findAll();
        }

        if (request.getFaultType() != null) {
            faults = faults.stream()
                    .filter(f -> request.getFaultType().equals(f.getFaultType()))
                    .toList();
        }

        if (request.getFaultLevel() != null) {
            faults = faults.stream()
                    .filter(f -> request.getFaultLevel().equals(f.getFaultLevel()))
                    .toList();
        }

        List<FaultPointInfo> faultInfos = new ArrayList<>();
        for (FaultPoint fault : faults) {
            FaultPointInfo info = convertToInfo(fault);
            if (request.getLongitude() != null && request.getLatitude() != null) {
                info.setDistanceFromQueryPoint(calculateDistance(
                    request.getLongitude(), request.getLatitude(),
                    info.getLongitude(), info.getLatitude()
                ));
            }
            faultInfos.add(info);
        }

        faultInfos.sort((a, b) -> {
            if (a.getDistanceFromQueryPoint() == null) return 0;
            if (b.getDistanceFromQueryPoint() == null) return 0;
            return Double.compare(a.getDistanceFromQueryPoint(), b.getDistanceFromQueryPoint());
        });

        result.setFaultPoints(faultInfos);
        result.setTotalCount(faultInfos.size());

        List<PipeNetwork> affectedPipes = new ArrayList<>();
        for (FaultPoint fault : faults) {
            if (fault.getPipeId() != null) {
                pipeNetworkRepository.findById(fault.getPipeId()).ifPresent(affectedPipes::add);
            }
        }
        result.setAffectedPipes(affectedPipes);

        log.info("故障点查询完成，共找到 {} 个故障点", faultInfos.size());
        return result;
    }

    @Transactional
    public FaultPoint createFaultPoint(FaultCreationRequest request) {
        FaultPoint fault = new FaultPoint();
        fault.setFaultCode("FLT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        fault.setFaultType(request.getFaultType());
        fault.setFaultLevel(request.getFaultLevel());
        fault.setDescription(request.getDescription());
        fault.setStatus("REPORTED");

        Point point = geometryFactory.createPoint(new Coordinate(
            request.getLongitude(),
            request.getLatitude(),
            request.getHeight() != null ? request.getHeight() : 0.0
        ));
        point.setSRID(4326);
        fault.setGeometry(point);

        if (request.getPipeCode() != null) {
            Optional<PipeNetwork> pipeOpt = pipeNetworkRepository.findByPipeCode(request.getPipeCode());
            if (pipeOpt.isPresent()) {
                PipeNetwork pipe = pipeOpt.get();
                fault.setPipeId(pipe.getId());
                fault.setPipeCode(pipe.getPipeCode());

                Double ratio = pipeNetworkRepository.getDistanceRatioAlongPipe(
                    pipe.getId(),
                    request.getLongitude(),
                    request.getLatitude(),
                    request.getHeight() != null ? request.getHeight() : 0.0
                );
                if (ratio != null && pipe.getLength() != null) {
                    fault.setDistanceFromStart(ratio * pipe.getLength());
                }
            }
        }

        FaultPoint saved = faultPointRepository.save(fault);
        log.info("故障点已创建: {}", saved.getFaultCode());
        return saved;
    }

    public FaultQueryResult locateFaultByPressure(Long pipeId, double[] pressureReadings) {
        FaultQueryResult result = new FaultQueryResult();
        result.setSuccess(true);

        List<FaultPointInfo> detectedFaults = new ArrayList<>();
        Optional<PipeNetwork> pipeOpt = pipeNetworkRepository.findById(pipeId);

        if (pipeOpt.isPresent()) {
            PipeNetwork pipe = pipeOpt.get();
            LineString geometry = pipe.getGeometry();

            if (geometry != null && pressureReadings.length >= 2) {
                double pressureDrop = Math.abs(pressureReadings[0] - pressureReadings[pressureReadings.length - 1]);
                double expectedDrop = 50000;

                if (pressureDrop > expectedDrop * 1.5) {
                    double leakPosition = findLeakPosition(pressureReadings, geometry);

                    Coordinate leakCoord = geometry.getCoordinateN(
                        (int) (leakPosition * (geometry.getNumPoints() - 1))
                    );

                    FaultPointInfo faultInfo = new FaultPointInfo();
                    faultInfo.setFaultCode("DETECTED-" + System.currentTimeMillis());
                    faultInfo.setFaultType("LEAK");
                    faultInfo.setFaultLevel("HIGH");
                    faultInfo.setDescription("通过压力数据分析检测到泄漏");
                    faultInfo.setLongitude(leakCoord.x);
                    faultInfo.setLatitude(leakCoord.y);
                    faultInfo.setHeight(leakCoord.getZ());
                    faultInfo.setPipeId(pipeId);
                    faultInfo.setPipeCode(pipe.getPipeCode());
                    faultInfo.setStatus("DETECTED");
                    faultInfo.setReportTime(LocalDateTime.now());
                    faultInfo.setDistanceFromStart(leakPosition * pipe.getLength());

                    detectedFaults.add(faultInfo);
                }
            }
        }

        result.setFaultPoints(detectedFaults);
        result.setTotalCount(detectedFaults.size());
        result.setMessage(detectedFaults.isEmpty() ? "未检测到故障" : "检测到 " + detectedFaults.size() + " 处潜在故障");

        return result;
    }

    private double findLeakPosition(double[] pressureReadings, LineString geometry) {
        double maxGradient = 0;
        int leakIndex = 0;

        for (int i = 1; i < pressureReadings.length; i++) {
            double gradient = Math.abs(pressureReadings[i] - pressureReadings[i - 1]);
            if (gradient > maxGradient) {
                maxGradient = gradient;
                leakIndex = i;
            }
        }

        return (double) leakIndex / pressureReadings.length;
    }

    private double calculateDistance(double lon1, double lat1, double lon2, double lat2) {
        final int R = 6371000;
        double latDistance = Math.toRadians(lat2 - lat1);
        double lonDistance = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    private FaultPointInfo convertToInfo(FaultPoint fault) {
        FaultPointInfo info = new FaultPointInfo();
        info.setId(fault.getId());
        info.setFaultCode(fault.getFaultCode());
        info.setFaultType(fault.getFaultType());
        info.setFaultLevel(fault.getFaultLevel());
        info.setDescription(fault.getDescription());
        if (fault.getGeometry() != null) {
            Coordinate coord = fault.getGeometry().getCoordinate();
            info.setLongitude(coord.x);
            info.setLatitude(coord.y);
            info.setHeight(coord.getZ());
        }
        info.setPipeId(fault.getPipeId());
        info.setPipeCode(fault.getPipeCode());
        info.setDistanceFromStart(fault.getDistanceFromStart());
        info.setStatus(fault.getStatus());
        info.setReportTime(fault.getReportTime());
        return info;
    }

    public Optional<FaultPoint> getFaultById(Long id) {
        return faultPointRepository.findById(id);
    }

    public List<FaultPoint> getAllFaults() {
        return faultPointRepository.findAll();
    }

    @Transactional
    public void deleteFault(Long id) {
        faultPointRepository.deleteById(id);
    }
}
