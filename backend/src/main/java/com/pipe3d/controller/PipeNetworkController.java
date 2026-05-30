package com.pipe3d.controller;

import com.pipe3d.entity.PipeNetwork;
import com.pipe3d.service.PipeNetworkService;
import com.pipe3d.simulator.PipeSimulator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/pipes")
@RequiredArgsConstructor
public class PipeNetworkController {

    private final PipeNetworkService pipeNetworkService;
    private final PipeSimulator pipeSimulator;

    @GetMapping
    public ResponseEntity<List<PipeNetwork>> getAllPipes() {
        return ResponseEntity.ok(pipeNetworkService.getAllPipes());
    }

    @GetMapping("/{id}")
    public ResponseEntity<PipeNetwork> getPipeById(@PathVariable Long id) {
        return pipeNetworkService.getPipeById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/code/{pipeCode}")
    public ResponseEntity<PipeNetwork> getPipeByCode(@PathVariable String pipeCode) {
        return pipeNetworkService.getPipeByCode(pipeCode)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/type/{pipeType}")
    public ResponseEntity<List<PipeNetwork>> getPipesByType(@PathVariable String pipeType) {
        return ResponseEntity.ok(pipeNetworkService.getPipesByType(pipeType));
    }

    @PostMapping
    public ResponseEntity<PipeNetwork> createPipe(@RequestBody PipeNetwork pipe) {
        return ResponseEntity.ok(pipeNetworkService.createPipe(pipe));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PipeNetwork> updatePipe(@PathVariable Long id, @RequestBody PipeNetwork pipeDetails) {
        return ResponseEntity.ok(pipeNetworkService.updatePipe(id, pipeDetails));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletePipe(@PathVariable Long id) {
        pipeNetworkService.deletePipe(id);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/nearby")
    public ResponseEntity<List<PipeNetwork>> findPipesNearPoint(
            @RequestParam double lon,
            @RequestParam double lat,
            @RequestParam(defaultValue = "0") double height,
            @RequestParam(defaultValue = "50") double distance) {
        return ResponseEntity.ok(pipeNetworkService.findPipesNearPoint(lon, lat, height, distance));
    }

    @PostMapping("/{id}/simulate")
    public ResponseEntity<PipeSimulator.SimulationResult> simulateFlow(
            @PathVariable Long id,
            @RequestBody PipeSimulator.SimulationParams params) {
        return pipeNetworkService.getPipeById(id)
                .map(pipe -> ResponseEntity.ok(pipeSimulator.simulateSteadyFlow(pipe, params)))
                .orElse(ResponseEntity.notFound().build());
    }
}
