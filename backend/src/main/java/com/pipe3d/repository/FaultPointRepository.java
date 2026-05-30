package com.pipe3d.repository;

import com.pipe3d.entity.FaultPoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FaultPointRepository extends JpaRepository<FaultPoint, Long> {

    Optional<FaultPoint> findByFaultCode(String faultCode);

    List<FaultPoint> findByPipeId(Long pipeId);

    List<FaultPoint> findByStatus(String status);

    List<FaultPoint> findByFaultLevel(String faultLevel);

    @Query(value = "SELECT * FROM fault_point f WHERE ST_DWithin(f.geometry, ST_SetSRID(ST_MakePoint(:lon, :lat, :height), 4326)::geography, :distance)", nativeQuery = true)
    List<FaultPoint> findFaultsNearPoint(@Param("lon") double lon, @Param("lat") double lat, @Param("height") double height, @Param("distance") double distance);
}
