package com.pipe3d.controller;

import com.pipe3d.entity.BimModel;
import com.pipe3d.service.BimModelService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/bim")
@RequiredArgsConstructor
public class BimModelController {

    private final BimModelService bimModelService;

    @GetMapping
    public ResponseEntity<List<BimModel>> getAllModels() {
        return ResponseEntity.ok(bimModelService.getAllModels());
    }

    @GetMapping("/{id}")
    public ResponseEntity<BimModel> getModelById(@PathVariable Long id) {
        return bimModelService.getModelById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/type/{modelType}")
    public ResponseEntity<List<BimModel>> getModelsByType(@PathVariable String modelType) {
        return ResponseEntity.ok(bimModelService.getModelsByType(modelType));
    }

    @PostMapping("/upload")
    public ResponseEntity<BimModel> uploadModel(
            @RequestParam("file") MultipartFile file,
            @RequestParam("modelName") String modelName,
            @RequestParam(value = "modelType", defaultValue = "GENERIC") String modelType,
            @RequestParam("centerLongitude") Double centerLongitude,
            @RequestParam("centerLatitude") Double centerLatitude,
            @RequestParam(value = "centerHeight", defaultValue = "0") Double centerHeight,
            @RequestParam(value = "description", required = false) String description) throws IOException {
        return ResponseEntity.ok(bimModelService.uploadModel(
                file, modelName, modelType, centerLongitude, centerLatitude, centerHeight, description
        ));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> downloadModel(@PathVariable Long id) throws IOException {
        BimModel model = bimModelService.getModelById(id)
                .orElseThrow(() -> new RuntimeException("BIM模型不存在"));

        byte[] fileContent = bimModelService.getModelFile(id);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + model.getModelName() + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(fileContent);
    }

    @PutMapping("/{id}/transform")
    public ResponseEntity<BimModel> updateModelTransform(
            @PathVariable Long id,
            @RequestBody Map<String, Double> transform) {
        return ResponseEntity.ok(bimModelService.updateModelTransform(
                id,
                transform.get("centerLongitude"),
                transform.get("centerLatitude"),
                transform.get("centerHeight"),
                transform.get("rotationX"),
                transform.get("rotationY"),
                transform.get("rotationZ"),
                transform.get("scale")
        ));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteModel(@PathVariable Long id) {
        bimModelService.deleteModel(id);
        return ResponseEntity.ok().build();
    }
}
