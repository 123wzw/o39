package com.pipe3d.service;

import com.pipe3d.entity.BimModel;
import com.pipe3d.repository.BimModelRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class BimModelService {

    private final BimModelRepository bimModelRepository;
    private static final String UPLOAD_DIR = "uploads/bim/";
    private static final double MIN_LON = -180.0;
    private static final double MAX_LON = 180.0;
    private static final double MIN_LAT = -90.0;
    private static final double MAX_LAT = 90.0;

    public List<BimModel> getAllModels() {
        return bimModelRepository.findAll();
    }

    public Optional<BimModel> getModelById(Long id) {
        return bimModelRepository.findById(id);
    }

    public List<BimModel> getModelsByType(String modelType) {
        return bimModelRepository.findByModelType(modelType);
    }

    @Transactional
    public BimModel uploadModel(MultipartFile file, String modelName, String modelType,
                                 Double centerLongitude, Double centerLatitude, Double centerHeight,
                                 String description) throws IOException {

        if (centerLongitude == null || centerLatitude == null) {
            throw new IllegalArgumentException("BIM模型定位必须提供经纬度坐标");
        }

        if (centerLongitude < MIN_LON || centerLongitude > MAX_LON ||
            centerLatitude < MIN_LAT || centerLatitude > MAX_LAT) {
            throw new IllegalArgumentException(
                String.format("坐标超出WGS84范围: lon=%.6f, lat=%.6f", centerLongitude, centerLatitude));
        }

        if (Math.abs(centerLongitude) <= 90 && Math.abs(centerLatitude) > 90) {
            log.warn("检测到疑似经纬度颠倒 (lon={}, lat={}), 自动修正", centerLongitude, centerLatitude);
            double temp = centerLongitude;
            centerLongitude = centerLatitude;
            centerLatitude = temp;
        }

        if (centerHeight == null) {
            centerHeight = 0.0;
        }

        Files.createDirectories(Paths.get(UPLOAD_DIR));

        String originalFilename = file.getOriginalFilename();
        String fileExtension = originalFilename != null ?
                originalFilename.substring(originalFilename.lastIndexOf(".")) : ".glb";
        String storedFileName = UUID.randomUUID().toString() + fileExtension;

        Path filePath = Paths.get(UPLOAD_DIR + storedFileName);
        Files.copy(file.getInputStream(), filePath);

        BimModel bimModel = new BimModel();
        bimModel.setModelName(modelName);
        bimModel.setModelType(modelType);
        bimModel.setFilePath(filePath.toString());
        bimModel.setFileSize(file.getSize());
        bimModel.setFileFormat(getFileFormat(originalFilename));
        bimModel.setCenterLongitude(centerLongitude);
        bimModel.setCenterLatitude(centerLatitude);
        bimModel.setCenterHeight(centerHeight);
        bimModel.setDescription(description);
        bimModel.setStatus("ACTIVE");

        BimModel saved = bimModelRepository.save(bimModel);
        log.info("BIM模型已上传: {}, 定位: ({}, {}, {})", saved.getModelName(),
                centerLongitude, centerLatitude, centerHeight);
        return saved;
    }

    @Transactional
    public BimModel updateModelTransform(Long id, Double centerLongitude, Double centerLatitude,
                                          Double centerHeight, Double rotationX, Double rotationY,
                                          Double rotationZ, Double scale) {
        return bimModelRepository.findById(id)
                .map(model -> {
                    if (centerLongitude != null) model.setCenterLongitude(centerLongitude);
                    if (centerLatitude != null) model.setCenterLatitude(centerLatitude);
                    if (centerHeight != null) model.setCenterHeight(centerHeight);
                    if (rotationX != null) model.setRotationX(rotationX);
                    if (rotationY != null) model.setRotationY(rotationY);
                    if (rotationZ != null) model.setRotationZ(rotationZ);
                    if (scale != null) model.setScale(scale);
                    return bimModelRepository.save(model);
                })
                .orElseThrow(() -> new RuntimeException("BIM模型不存在: " + id));
    }

    @Transactional
    public void deleteModel(Long id) {
        bimModelRepository.findById(id).ifPresent(model -> {
            try {
                Files.deleteIfExists(Paths.get(model.getFilePath()));
            } catch (IOException e) {
                log.warn("无法删除BIM模型文件: {}", model.getFilePath(), e);
            }
            bimModelRepository.deleteById(id);
            log.info("BIM模型已删除: {}", model.getModelName());
        });
    }

    public byte[] getModelFile(Long id) throws IOException {
        BimModel model = bimModelRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("BIM模型不存在: " + id));
        return Files.readAllBytes(Paths.get(model.getFilePath()));
    }

    private String getFileFormat(String filename) {
        if (filename == null) return "UNKNOWN";
        String ext = filename.substring(filename.lastIndexOf(".") + 1).toUpperCase();
        return switch (ext) {
            case "GLB", "GLTF" -> "GLTF";
            case "IFC" -> "IFC";
            case "DAE" -> "COLLADA";
            case "OBJ" -> "OBJ";
            case "FBX" -> "FBX";
            default -> ext;
        };
    }
}
