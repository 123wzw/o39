package com.pipe3d.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.locationtech.jts.geom.Point;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "pipe_node")
public class PipeNode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "node_code", unique = true, nullable = false)
    private String nodeCode;

    @Column(name = "node_name")
    private String nodeName;

    @Column(name = "node_type")
    private String nodeType;

    @Column(name = "geometry", columnDefinition = "Geometry(PointZ, 4326)")
    private Point geometry;

    @Column(name = "elevation")
    private Double elevation;

    @Column(name = "depth")
    private Double depth;

    @Column(name = "diameter")
    private Double diameter;

    @Column(name = "material")
    private String material;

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
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}
