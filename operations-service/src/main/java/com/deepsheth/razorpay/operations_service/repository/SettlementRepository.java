package com.deepsheth.razorpay.operations_service.repository;

import com.deepsheth.razorpay.common_lib.enums.SettlementStatus;
import com.deepsheth.razorpay.operations_service.entity.Settlement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SettlementRepository extends JpaRepository<Settlement, UUID> {
    List<Settlement> findBySettlementStatus(SettlementStatus settlementStatus);
}
