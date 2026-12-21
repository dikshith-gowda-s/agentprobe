package com.agentprobe.store;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RunRecordRepository extends JpaRepository<RunRecord, Long> {
    Optional<RunRecord> findTopByOrderByIdDesc();
    List<RunRecord> findAllByOrderByIdDesc();
}
