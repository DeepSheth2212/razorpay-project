package com.deepsheth.razorpay.operations_service.settlement;

import com.deepsheth.razorpay.common_lib.entity.Money;
import com.deepsheth.razorpay.common_lib.util.RandomizerUtil;
import com.deepsheth.razorpay.operations_service.settlement.dto.BankTransferResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@Slf4j
public class BankTransferProcessorImpl implements BankTransferProcessor {
    @Override
    public BankTransferResult initiate(UUID settlementId, UUID merchantId, Money amount, String bankAccount, String ifsc) {
        //call the bank api
        String registrationRef = "TXN_" + RandomizerUtil.randomBase64(12);
        log.debug("Bank transfer call completed for settlementId: {}, Registration Ref: {}", settlementId, registrationRef);
        return new BankTransferResult(registrationRef);
    }
}
