package com.deepsheth.razorpay.payment_service.simulator;

import com.deepsheth.razorpay.common_lib.enums.ChaosMode;
import com.deepsheth.razorpay.common_lib.enums.PaymentStatus;
import com.deepsheth.razorpay.common_lib.util.RandomizerUtil;
import com.deepsheth.razorpay.payment_service.entity.Payment;
import com.deepsheth.razorpay.payment_service.repository.PaymentRepository;
import com.deepsheth.razorpay.payment_service.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class BankCallbackSimulator {

    private final PaymentRepository paymentRepository;
    private final PaymentService paymentService;
    private final SimulatorConfig simulatorConfig;

    //this method gets called at fixed interval (here default is 5 seconds) and finds all the prev payments (older than 1 sec) which are in AUTHORIZING status
//    @Scheduled(fixedDelayString = "${payment.simulator.poll-interval-ms:5000}")
    public void processCallbacks() {
        LocalDateTime globalWindow = LocalDateTime.now().minusSeconds(1);
        List<Payment> candidates = paymentRepository.findByStatusAndCreatedAtBefore(PaymentStatus.AUTHORIZING, globalWindow);
        log.info("Simulating payments for {} payments", candidates.size());
        if (candidates.isEmpty()) return;
        for (Payment payment : candidates) {
            simulateCallback(payment);
        }
    }

    private void simulateCallback(Payment payment) {
        SimulatorConfig.MethodSimulatorConfig methodSimulatorConfig = simulatorConfig.configFor(payment.getMethod());
        LocalDateTime dueAt = dueAt(payment, methodSimulatorConfig);
        if (LocalDateTime.now().isBefore(dueAt)) {
            return;
        }

        ChaosMode chaosMode = simulatorConfig.getChaosMode();

        switch (chaosMode) {
            case SUCCESS -> resolve(payment, true);
            case FAILURE -> resolve(payment, false);
            case TIMEOUT -> {
                //in case of timeout we want to simulate that all payments get piled up so we don't do anything
                log.debug("BankCallback simulator: Payment Timed out");
            }
            case NORMAL, SLOW -> resolve(payment, shouldApprove(payment, methodSimulatorConfig));
        }
    }

    //this is actual resolve method that mocks the bank's payment resolve method
    private void resolve(Payment payment, Boolean approve) {
        if (approve) {
            String bankRef = "SIM_BANK_REF" + RandomizerUtil.randomBase64(8);
            paymentService.resolveAuthorization(payment.getId(), true, bankRef, null, null); //this is not mock method, this method is real and will be there in the Payment service. Since this method will be called by the Payment processor to our payment gateway to tell whether payment is authorized by bank or not.
        } else {
            paymentService.resolveAuthorization(payment.getId(), false, null, "SIM_BANK_ERROR_CODE", "Simulated bank declined");
            //this tells our gateway that payment is not authorized due to some error code and error description. which we simulated here with mock error code and description.
        }
    }

    //this method is to simulate payment approve/reject based on the configured success rate for particular payment method
    private boolean shouldApprove(Payment payment, SimulatorConfig.MethodSimulatorConfig methodSimulatorConfig) {
        int bucket = Math.abs(payment.getId().hashCode()) % 100; //this bucket will give number between 0 to 99
        return bucket < methodSimulatorConfig.getSuccessRate(); //for example if success rate of the method is 90% then in  most of the time this the bucket value will be less than 90. (since the bucket value will be random value between 0 to 99).
    }

    //this method basically returns due time at which the payment should be resolved by the bank. Just to mock real world bank scenarios here we added this delay.
    private LocalDateTime dueAt(Payment payment, SimulatorConfig.MethodSimulatorConfig methodSimulatorConfig) {
        int range = methodSimulatorConfig.getMaxDelaySeconds() - methodSimulatorConfig.getMinDelaySeconds();
        int delaySeconds = methodSimulatorConfig.getMinDelaySeconds() + Math.abs(payment.getId().hashCode()) % (range + 1);
        if (simulatorConfig.getChaosMode() == ChaosMode.SLOW) {
            delaySeconds = delaySeconds * 2;
        }
        return payment.getCreatedAt().plusSeconds(delaySeconds);
    }
}
