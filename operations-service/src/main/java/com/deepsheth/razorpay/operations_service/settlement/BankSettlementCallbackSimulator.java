package com.deepsheth.razorpay.operations_service.settlement;

import com.deepsheth.razorpay.common_lib.enums.SettlementStatus;
import com.deepsheth.razorpay.operations_service.entity.Settlement;
import com.deepsheth.razorpay.operations_service.repository.SettlementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class BankSettlementCallbackSimulator {

    private final SettlementRepository settlementRepository;
    private final SettlementTransactionExecutor settlementTransactionExecutor;

    @Scheduled(fixedDelay = 5000)
    public void processCallbacks() {
        List<Settlement> settlements = settlementRepository.findBySettlementStatus(SettlementStatus.TRANSFER_PENDING);
        if (settlements.isEmpty()) return;
        for (Settlement settlement : settlements) {
            simulateCallback(settlement);
        }
    }

    private void simulateCallback(Settlement settlement) {
        log.info("Initiating settlement callback for settlement {}", settlement.getId());
        settlementTransactionExecutor.resolveTransfer(settlement.getId(), null, null);
    }

}
