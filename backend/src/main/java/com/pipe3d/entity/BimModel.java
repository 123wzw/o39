package com.pipe3d.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "bim_model")
public class BimModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "model_name", nullable = false)
    private String modelName;

    @Column(name = "model_type")
    private String modelType;

    @Column(name = "file_path")
    private String filePath;

    @Column(name = "file_size")
    private Long fileSize;

    @Column(name = "file_format")
    private String fileFormat;

    @Column(name = "center_longitude")
    private Double centerLongitude;

    @Column(name = "center_latitude")
    private Double centerLatitude;

    @Column(name = "center_height")
    private Double centerHeight;

    @Column(name = "rotation_x")
    private Double rotationX;

    @Column(name = "rotation_y")
    private Double rotationY;

    @Column(name = "rotation_z")
    private Double rotationZ;

    @Column(name = "scale")
    private Double scale;

    @Column(name = "description")
    private String description;

    @Column(name = "status")
    private String status;

    @Column(name = "create_time")
    private LocalDateTime createTime;

    @Column(name = "update_time")
    private LocalDateTime updateTime;

    @PrePersist
    protected void onCreate() {
        createTime = LocalDateTime.now();
        updateTime = LocalDateTime.now();
        if (scale == null) {
            scale = 1.0;
        }
        if (rotationX == null) rotationX = 0.0;
        if (rotationY == null) rotationY = 0.0;
        if (rotationZ == null) rotationZ = 0.0;
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}
