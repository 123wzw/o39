package com.pipe3d.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Point;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "pipe_network")
public class PipeNetwork {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pipe_code", unique = true, nullable = false)
    private String pipeCode;

    @Column(name = "pipe_name")
    private String pipeName;

    @Column(name = "pipe_type", nullable = false)
    private String pipeType;

    @Column(name = "diameter")
    private Double diameter;

    @Column(name = "material")
    private String material;

    @Column(name = "depth")
    private Double depth;

    @Column(name = "pressure_level")
    private String pressureLevel;

    @Column(name = "geometry", columnDefinition = "Geometry(LineStringZ, 4326)")
    private LineString geometry;

    @Column(name = "start_point", columnDefinition = "Geometry(PointZ, 4326)")
    private Point startPoint;

    @Column(name = "end_point", columnDefinition = "Geometry(PointZ, 4326)")
    private Point endPoint;

    @Column(name = "length")
    private Double length;

    @Column(name = "status")
    private String status;

    @Column(name = "installation_date")
    private LocalDateTime installationDate;

    @Column(name = "last_inspection_date")
    private LocalDateTime lastInspectionDate;

    @Column(name = "create_time")
    private LocalDateTime createTime;

    @Column(name = "update_time")
    private LocalDateTime updateTime;

    @PrePersist
    protected void onCreate() {
        createTime = LocalDateTime.now();
        updateTime = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}
