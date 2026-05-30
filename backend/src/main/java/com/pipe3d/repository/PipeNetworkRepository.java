package com.pipe3d.repository;

import com.pipe3d.entity.PipeNetwork;
import org.locationtech.jts.geom.Point;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PipeNetworkRepository extends JpaRepository<PipeNetwork, Long> {

    Optional<PipeNetwork> findByPipeCode(String pipeCode);

    List<PipeNetwork> findByPipeType(String pipeType);

    List<PipeNetwork> findByStatus(String status);

    @Query(value = "SELECT * FROM pipe_network p WHERE ST_DWithin(p.geometry, ST_SetSRID(ST_MakePoint(:lon, :lat, :height), 4326)::geography, :distance)", nativeQuery = true)
    List<PipeNetwork> findPipesNearPoint(@Param("lon") double lon, @Param("lat") double lat, @Param("height") double height, @Param("distance") double distance);

    @Query(value = "SELECT * FROM pipe_network p WHERE ST_Intersects(p.geometry, ST_SetSRID(ST_MakePoint(:lon, :lat, :height), 4326))", nativeQuery = true)
    List<PipeNetwork> findPipesIntersectingPoint(@Param("lon") double lon, @Param("lat") double lat, @Param("height") double height);

    @Query(value = "SELECT ST_LineLocatePoint(p.geometry, ST_SetSRID(ST_MakePoint(:lon, :lat, :height), 4326)) FROM pipe_network p WHERE p.id = :pipeId", nativeQuery = true)
    Double getDistanceRatioAlongPipe(@Param("pipeId") Long pipeId, @Param("lon") double lon, @Param("lat") double lat, @Param("height") double height);

    @Query(value = "SELECT ST_Length(p.geometry::geography) FROM pipe_network p WHERE p.id = :pipeId", nativeQuery = true)
    Double calculatePipeLength(@Param("pipeId") Long pipeId);
}
