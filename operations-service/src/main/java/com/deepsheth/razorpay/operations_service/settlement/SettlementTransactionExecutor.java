package com.deepsheth.razorpay.operations_service.settlement;

import com.deepsheth.razorpay.common_lib.dto.PaymentSettlementView;
import com.deepsheth.razorpay.common_lib.dto.SettlementBankDetails;
import com.deepsheth.razorpay.common_lib.entity.Money;
import com.deepsheth.razorpay.common_lib.enums.EventAggregateType;
import com.deepsheth.razorpay.common_lib.enums.SettlementStatus;
import com.deepsheth.razorpay.common_lib.exception.ResourceNotFoundException;
import com.deepsheth.razorpay.operations_service.client.MerchantServiceClient;
import com.deepsheth.razorpay.operations_service.client.PaymentServiceClient;
import com.deepsheth.razorpay.operations_service.entity.Settlement;
import com.deepsheth.razorpay.operations_service.entity.SettlementPayment;
import com.deepsheth.razorpay.operations_service.entity.SettlementPaymentId;
import com.deepsheth.razorpay.operations_service.outbox.OutboxEventPublisher;
import com.deepsheth.razorpay.operations_service.repository.SettlementPaymentRepository;
import com.deepsheth.razorpay.operations_service.repository.SettlementRepository;
import com.deepsheth.razorpay.operations_service.settlement.dto.BankTransferResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class SettlementTransactionExecutor {

    private final SettlementRepository settlementRepository;
    private static final double FEE_RATE = 0.02;
    private static final double GST_RATE = 0.18;
    private final SettlementPaymentRepository settlementPaymentRepository;
    private final BankTransferProcessor bankTransferProcessor;
    private final OutboxEventPublisher outboxEventPublisher;
    private final MerchantServiceClient merchantServiceClient;
    private final PaymentServiceClient paymentServiceClient;

    @Transactional
    public void processForMerchant(UUID merchantID, LocalDate settlementDate) {
        List<PaymentSettlementView> unsettledPayments = paymentServiceClient.findUnsettledCapturedPayments(merchantID);
        if (unsettledPayments.isEmpty()) return;

        log.info("Processing {} unsettled payments for merchant: {} on date: {}", unsettledPayments.size(), merchantID, settlementDate);

        Integer grossUnits = unsettledPayments.stream()
                .map(PaymentSettlementView::amountUnits)
                .reduce(Integer::sum)
                .orElse(0);

        Money gross = Money.of(grossUnits, unsettledPayments.getFirst().currency());

        int fee = Math.toIntExact(Math.round(gross.getAmountUnits() * FEE_RATE));
        int gst = Math.toIntExact(Math.round(gross.getAmountUnits() * GST_RATE));
        Money feeAmount = Money.of(fee, gross.getCurrency());
        Money gstAmount = Money.of(gst, gross.getCurrency());

        Money netAmount = gross.substract(feeAmount).substract(gstAmount);

        Settlement settlement = Settlement.builder()
                .merchantId(merchantID)
                .grossAmount(gross)
                .feeAmount(feeAmount)
                .gstAmount(gstAmount)
                .netAmount(netAmount)
                .settlementStatus(SettlementStatus.INITIATED)
                .build();

        settlementRepository.save(settlement);

        try {
            List<SettlementPayment> links = new ArrayList<>();
            for (PaymentSettlementView payment : unsettledPayments) {
                links.add(SettlementPayment.builder()
                        .id(new SettlementPaymentId(settlement.getId(), payment.paymentId()))
                        .settlement(settlement)
                        .build());
            }

            settlementPaymentRepository.saveAll(links);

            SettlementBankDetails settlementBankDetails = merchantServiceClient.getSettlementBankDetails(merchantID);

            //call the bank transfer service to transfer net amount to merchant settlement bank details
            BankTransferResult bankTransferResult = bankTransferProcessor.initiate(settlement.getId(), merchantID, netAmount, settlementBankDetails.accountNumber(), settlementBankDetails.ifsc());

            settlement.setSettlementStatus(SettlementStatus.TRANSFER_PENDING);
            settlement.setBankReference(bankTransferResult.registrationRef());

            settlementRepository.save(settlement);
        } catch (Exception e) {
            log.error("Settlement failed for settlementId: {}, with Exception: {}, on date: {}", settlement.getId(), e.getMessage(), settlementDate);
            settlement.setSettlementStatus(SettlementStatus.FAILED);
            settlementRepository.save(settlement);
        }
    }

    @Transactional
    public void resolveTransfer(UUID settlementId, String errorCode, String errorDescription) {

        Settlement settlement = settlementRepository.findById(settlementId).orElseThrow(() -> new ResourceNotFoundException("Settlement", settlementId));

        if (!settlement.getSettlementStatus().equals(SettlementStatus.TRANSFER_PENDING)) {
            log.info("Settlement Resolved, skipping for id: {}", settlement.getId());
            return;
        }

        if (errorCode == null) { //success
            settlement.setSettlementStatus(SettlementStatus.PROCESSED);
            settlement.setProcessedAt(LocalDateTime.now());
            settlementRepository.save(settlement);

            List<SettlementPayment> settlementPaymentList = settlementPaymentRepository.findBySettlement(settlement);
            List<UUID> paymentIds = settlementPaymentList.stream()
                    .map(SettlementPayment::getId)
                    .map(SettlementPaymentId::getPaymentId)
                    .toList();
            paymentServiceClient.markSettled(paymentIds);

            log.info("Settlement processed successfully for settlementId: {}", settlement.getId());
            outboxEventPublisher.publish(EventAggregateType.SETTLEMENT, settlementId, "SETTLEMENT_PROCESSED", Map.of(
                    "settlementId", settlement.getId(),
                    "merchantId", settlement.getMerchantId(),
                    "status", settlement.getSettlementStatus().name(),
                    "settlementAmount", settlement.getNetAmount().getAmountUnits(),
                    "settlementCurrency", settlement.getNetAmount().getCurrency()
            ));
        } else { // failed
            settlement.setSettlementStatus(SettlementStatus.FAILED);
            settlement.setProcessedAt(LocalDateTime.now());
            settlement.setFailureReason(errorCode + " : " + errorDescription);
            settlementRepository.save(settlement);
            log.warn("Settlement failed for settlementId: {}", settlement.getId());
            outboxEventPublisher.publish(EventAggregateType.SETTLEMENT, settlementId, "SETTLEMENT_FAILED", Map.of(
                    "settlementId", settlement.getId(),
                    "merchantId", settlement.getMerchantId(),
                    "status", settlement.getSettlementStatus().name(),
                    "settlementAmount", settlement.getNetAmount().getAmountUnits(),
                    "settlementCurrency", settlement.getNetAmount().getCurrency()
            ));
        }

    }

}
