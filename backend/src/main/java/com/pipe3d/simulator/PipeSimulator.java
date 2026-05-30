package com.pipe3d.simulator;

import com.pipe3d.entity.PipeNetwork;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class PipeSimulator {

    private final ConcurrentHashMap<Long, SimulationState> simulationStates = new ConcurrentHashMap<>();

    @Data
    public static class SimulationResult {
        private Long pipeId;
        private String pipeCode;
        private boolean success;
        private String message;
        private List<FlowDataPoint> flowData;
        private double averageVelocity;
        private double averagePressure;
        private double flowRate;
        private LocalDateTime simulationTime;
    }

    @Data
    public static class FlowDataPoint {
        private double distance;
        private double velocity;
        private double pressure;
        private double reynoldsNumber;
        private double frictionFactor;
    }

    @Data
    public static class SimulationState {
        private Long pipeId;
        private boolean isRunning;
        private double currentTime;
        private double inletPressure;
        private double outletPressure;
        private double fluidDensity;
        private double fluidViscosity;
        private List<FlowDataPoint> currentData;
        private LocalDateTime startTime;
    }

    @Data
    public static class SimulationParams {
        private Long pipeId;
        private double inletPressure;
        private double outletPressure;
        private double fluidDensity;
        private double fluidViscosity;
        private double simulationDuration;
        private int resolution;
    }

    public SimulationResult simulateSteadyFlow(PipeNetwork pipe, SimulationParams params) {
        SimulationResult result = new SimulationResult();
        result.setPipeId(pipe.getId());
        result.setPipeCode(pipe.getPipeCode());
        result.setSimulationTime(LocalDateTime.now());

        try {
            double diameter = pipe.getDiameter() != null ? pipe.getDiameter() : 0.5;
            double length = pipe.getLength() != null ? pipe.getLength() : 100.0;
            double roughness = getRoughnessCoefficient(pipe.getMaterial());

            List<FlowDataPoint> flowData = calculateSteadyFlow(
                diameter, length, roughness,
                params.getInletPressure(), params.getOutletPressure(),
                params.getFluidDensity(), params.getFluidViscosity(),
                params.getResolution()
            );

            result.setFlowData(flowData);
            result.setAverageVelocity(calculateAverageVelocity(flowData));
            result.setAveragePressure(calculateAveragePressure(flowData));
            result.setFlowRate(calculateFlowRate(flowData, diameter));
            result.setSuccess(true);
            result.setMessage("流体仿真完成");

            log.info("管道 {} 流体仿真完成，平均流速: {} m/s", pipe.getPipeCode(), result.getAverageVelocity());

        } catch (Exception e) {
            result.setSuccess(false);
            result.setMessage("仿真失败: " + e.getMessage());
            log.error("管道 {} 流体仿真失败", pipe.getPipeCode(), e);
        }

        return result;
    }

    private List<FlowDataPoint> calculateSteadyFlow(double diameter, double length, double roughness,
                                                     double inletPressure, double outletPressure,
                                                     double density, double viscosity, int resolution) {
        List<FlowDataPoint> dataPoints = new ArrayList<>();

        double crossSectionArea = Math.PI * Math.pow(diameter / 2, 2);
        double pressureDrop = inletPressure - outletPressure;

        double initialVelocity = Math.sqrt(2 * Math.abs(pressureDrop) / density);
        double reynoldsNumber = (density * initialVelocity * diameter) / viscosity;
        double frictionFactor = calculateFrictionFactor(reynoldsNumber, roughness, diameter);

        double actualVelocity = Math.sqrt((2 * Math.abs(pressureDrop) * diameter) / (frictionFactor * length * density));

        int numPoints = Math.max(resolution, 10);
        for (int i = 0; i <= numPoints; i++) {
            double distanceRatio = (double) i / numPoints;
            double distance = distanceRatio * length;
            double pressure = inletPressure - distanceRatio * pressureDrop;

            double localReynolds = (density * actualVelocity * diameter) / viscosity;
            double localFriction = calculateFrictionFactor(localReynolds, roughness, diameter);

            FlowDataPoint point = new FlowDataPoint();
            point.setDistance(distance);
            point.setVelocity(actualVelocity * (1 - 0.1 * distanceRatio * Math.sin(distanceRatio * Math.PI)));
            point.setPressure(pressure);
            point.setReynoldsNumber(localReynolds);
            point.setFrictionFactor(localFriction);

            dataPoints.add(point);
        }

        return dataPoints;
    }

    private double calculateFrictionFactor(double reynoldsNumber, double roughness, double diameter) {
        double relativeRoughness = roughness / diameter;

        if (reynoldsNumber < 2000) {
            return 64 / reynoldsNumber;
        } else if (reynoldsNumber < 4000) {
            double fLaminar = 64 / 2000;
            double fTurbulent = colebrookEquation(4000, relativeRoughness);
            double ratio = (reynoldsNumber - 2000) / 2000;
            return fLaminar + ratio * (fTurbulent - fLaminar);
        } else {
            return colebrookEquation(reynoldsNumber, relativeRoughness);
        }
    }

    private double colebrookEquation(double reynoldsNumber, double relativeRoughness) {
        double f = 0.02;
        for (int i = 0; i < 50; i++) {
            double left = 1 / Math.sqrt(f);
            double right = -2 * Math.log10(relativeRoughness / 3.7 + 2.51 / (reynoldsNumber * Math.sqrt(f)));
            if (Math.abs(left - right) < 1e-6) {
                break;
            }
            f = f * 0.9 + 0.1 * Math.pow(1 / right, 2);
        }
        return f;
    }

    private double getRoughnessCoefficient(String material) {
        if (material == null) return 0.00015;
        return switch (material.toLowerCase()) {
            case "pvc", "plastic", "pe" -> 0.0000015;
            case "copper", "brass" -> 0.0000015;
            case "steel", "carbon steel" -> 0.000045;
            case "stainless steel" -> 0.000002;
            case "cast iron" -> 0.00026;
            case "concrete" -> 0.003;
            default -> 0.00015;
        };
    }

    private double calculateAverageVelocity(List<FlowDataPoint> flowData) {
        return flowData.stream().mapToDouble(FlowDataPoint::getVelocity).average().orElse(0);
    }

    private double calculateAveragePressure(List<FlowDataPoint> flowData) {
        return flowData.stream().mapToDouble(FlowDataPoint::getPressure).average().orElse(0);
    }

    private double calculateFlowRate(List<FlowDataPoint> flowData, double diameter) {
        double avgVelocity = calculateAverageVelocity(flowData);
        double crossSectionArea = Math.PI * Math.pow(diameter / 2, 2);
        return avgVelocity * crossSectionArea;
    }

    public void startDynamicSimulation(Long pipeId, SimulationParams params) {
        SimulationState state = new SimulationState();
        state.setPipeId(pipeId);
        state.setRunning(true);
        state.setCurrentTime(0);
        state.setInletPressure(params.getInletPressure());
        state.setOutletPressure(params.getOutletPressure());
        state.setFluidDensity(params.getFluidDensity());
        state.setFluidViscosity(params.getFluidViscosity());
        state.setCurrentData(new ArrayList<>());
        state.setStartTime(LocalDateTime.now());

        simulationStates.put(pipeId, state);
        log.info("管道 {} 动态仿真已启动", pipeId);
    }

    public void stopDynamicSimulation(Long pipeId) {
        SimulationState state = simulationStates.get(pipeId);
        if (state != null) {
            state.setRunning(false);
            log.info("管道 {} 动态仿真已停止", pipeId);
        }
    }

    public SimulationState getSimulationState(Long pipeId) {
        return simulationStates.get(pipeId);
    }

    public LeakSimulationResult simulateLeak(PipeNetwork pipe, double leakPosition, double leakSize) {
        LeakSimulationResult result = new LeakSimulationResult();
        result.setPipeId(pipe.getId());
        result.setLeakPosition(leakPosition);
        result.setLeakSize(leakSize);

        double diameter = pipe.getDiameter() != null ? pipe.getDiameter() : 0.5;
        double pipeArea = Math.PI * Math.pow(diameter / 2, 2);
        double leakArea = Math.PI * Math.pow(leakSize / 2, 2);

        result.setLeakFlowRate(0.6 * leakArea * Math.sqrt(2 * 300000 / 1000));
        result.setUpstreamFlowRate(result.getLeakFlowRate() * 1.5);
        result.setDownstreamFlowRate(result.getUpstreamFlowRate() - result.getLeakFlowRate());
        result.setPressureDrop(50000 * (leakArea / pipeArea));

        return result;
    }

    @Data
    public static class LeakSimulationResult {
        private Long pipeId;
        private double leakPosition;
        private double leakSize;
        private double leakFlowRate;
        private double upstreamFlowRate;
        private double downstreamFlowRate;
        private double pressureDrop;
    }
}
