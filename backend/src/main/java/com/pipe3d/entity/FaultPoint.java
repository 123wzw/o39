package com.pipe3d.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.locationtech.jts.geom.Point;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "fault_point")
public class FaultPoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "fault_code", unique = true, nullable = false)
    private String faultCode;

    @Column(name = "fault_type")
    private String faultType;

    @Column(name = "fault_level")
    private String faultLevel;

    @Column(name = "description")
    private String description;

    @Column(name = "geometry", columnDefinition = "Geometry(PointZ, 4326)")
    private Point geometry;

    @Column(name = "pipe_id")
    private Long pipeId;

    @Column(name = "pipe_code")
    private String pipeCode;

    @Column(name = "distance_from_start")
    private Double distanceFromStart;

    @Column(name = "status")
    private String status;

    @Column(name = "report_time")
    private LocalDateTime reportTime;

    @Column(name = "repair_time")
    private LocalDateTime repairTime;

    @Column(name = "create_time")
    private LocalDateTime createTime;

    @Column(name = "update_time")
    private LocalDateTime updateTime;

    @PrePersist
    protected void onCreate() {
        createTime = LocalDateTime.now();
        updateTime = LocalDateTime.now();
        if (reportTime == null) {
            reportTime = LocalDateTime.now();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}
