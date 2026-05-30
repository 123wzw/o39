package com.pipe3d.repository;

import com.pipe3d.entity.PipeNode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PipeNodeRepository extends JpaRepository<PipeNode, Long> {

    Optional<PipeNode> findByNodeCode(String nodeCode);

    List<PipeNode> findByNodeType(String nodeType);

    @Query(value = "SELECT * FROM pipe_node n WHERE ST_DWithin(n.geometry, ST_SetSRID(ST_MakePoint(:lon, :lat, :height), 4326)::geography, :distance)", nativeQuery = true)
    List<PipeNode> findNodesNearPoint(@Param("lon") double lon, @Param("lat") double lat, @Param("height") double height, @Param("distance") double distance);
}
