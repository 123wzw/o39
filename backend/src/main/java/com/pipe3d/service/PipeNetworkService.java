package com.pipe3d.service;

import com.pipe3d.entity.PipeNetwork;
import com.pipe3d.repository.PipeNetworkRepository;
import com.pipe3d.simulator.PipeSimulator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PipeNetworkService {

    private final PipeNetworkRepository pipeNetworkRepository;
    private final GeometryFactory geometryFactory = new GeometryFactory();

    public List<PipeNetwork> getAllPipes() {
        return pipeNetworkRepository.findAll();
    }

    public Optional<PipeNetwork> getPipeById(Long id) {
        return pipeNetworkRepository.findById(id);
    }

    public Optional<PipeNetwork> getPipeByCode(String pipeCode) {
        return pipeNetworkRepository.findByPipeCode(pipeCode);
    }

    public List<PipeNetwork> getPipesByType(String pipeType) {
        return pipeNetworkRepository.findByPipeType(pipeType);
    }

    @Transactional
    public PipeNetwork createPipe(PipeNetwork pipe) {
        return pipeNetworkRepository.save(pipe);
    }

    @Transactional
    public PipeNetwork updatePipe(Long id, PipeNetwork pipeDetails) {
        return pipeNetworkRepository.findById(id)
                .map(pipe -> {
                    pipe.setPipeCode(pipeDetails.getPipeCode());
                    pipe.setPipeName(pipeDetails.getPipeName());
                    pipe.setPipeType(pipeDetails.getPipeType());
                    pipe.setDiameter(pipeDetails.getDiameter());
                    pipe.setMaterial(pipeDetails.getMaterial());
                    pipe.setDepth(pipeDetails.getDepth());
                    pipe.setPressureLevel(pipeDetails.getPressureLevel());
                    pipe.setGeometry(pipeDetails.getGeometry());
                    pipe.setStartPoint(pipeDetails.getStartPoint());
                    pipe.setEndPoint(pipeDetails.getEndPoint());
                    pipe.setStatus(pipeDetails.getStatus());
                    pipe.setInstallationDate(pipeDetails.getInstallationDate());
                    return pipeNetworkRepository.save(pipe);
                })
                .orElseThrow(() -> new RuntimeException("管道不存在: " + id));
    }

    @Transactional
    public void deletePipe(Long id) {
        pipeNetworkRepository.deleteById(id);
    }

    public List<PipeNetwork> findPipesNearPoint(double lon, double lat, double height, double distance) {
        return pipeNetworkRepository.findPipesNearPoint(lon, lat, height, distance);
    }

    public PipeSimulator.SimulationResult simulateFlow(Long pipeId, PipeSimulator.SimulationParams params) {
        return null;
    }
}
