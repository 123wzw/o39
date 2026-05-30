package com.pipe3d.repository;

import com.pipe3d.entity.BimModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BimModelRepository extends JpaRepository<BimModel, Long> {

    Optional<BimModel> findByModelName(String modelName);

    List<BimModel> findByModelType(String modelType);

    List<BimModel> findByStatus(String status);
}
