package com.carenest.backend.service.impl;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CaregiverWalletService;
import com.carenest.backend.service.CaregiverWalletService.CaregiverPolicyUpdateRequest;
import com.carenest.backend.service.CaregiverWalletService.WalletTopUpRequest;
import com.carenest.backend.service.CaregiverWalletService.WalletWithdrawRequest;
import com.carenest.backend.service.CaregiverWalletService.WithdrawMode;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CaregiverWalletAndRevenueTest {
    private static final String CAREGIVER_ID = "f0000000-0000-0000-0000-000000000002";
    private static final String MANAGER_ID = "c0000000-0000-0000-0000-000000000001";

    private JdbcTemplate jdbc;
    private CaregiverRepository caregivers;
    private ServiceRequestRepository requests;
    private CaregiverWalletServiceImpl service;

    private CustomUserDetails caregiverActor;
    private CustomUserDetails managerActor;
    private Caregiver caregiver;

    private int policyCommissionPct = 10;
    private long policyMinWallet = 100_000L;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        caregivers = mock(CaregiverRepository.class);
        requests = mock(ServiceRequestRepository.class);
        service = new CaregiverWalletServiceImpl(jdbc, caregivers, requests);

        caregiverActor = new CustomUserDetails(CAREGIVER_ID, "0904000445", UserRole.CAREGIVER, true, false, null, "Lan Anh");
        managerActor = new CustomUserDetails(MANAGER_ID, "0903000333", UserRole.MANAGER, true, false, null, "Manager");

        caregiver = new Caregiver();
        caregiver.setId(CAREGIVER_ID);
        caregiver.setFullName("Nguyễn Thị Lan Anh");
        caregiver.setPhone("0904000445");
        caregiver.setAccountStatus(AccountStatus.ACTIVE);
        caregiver.setRecruitmentStatus(RecruitmentStatus.APPROVED);
        caregiver.setWalletBalanceVnd(0L);

        when(caregivers.findById(CAREGIVER_ID)).thenReturn(Optional.of(caregiver));
        when(caregivers.findForUpdate(CAREGIVER_ID)).thenReturn(Optional.of(caregiver));
        when(caregivers.save(any(Caregiver.class))).thenAnswer(inv -> inv.getArgument(0));
        when(requests.findByCaregiver_IdAndStatusIn(eq(CAREGIVER_ID), any(), any(Pageable.class)))
                .thenReturn(org.springframework.data.domain.Page.empty());

        when(jdbc.query(anyString(), any(RowMapper.class), eq("CAREGIVER_WALLET_POLICY"), eq("DEFAULT")))
                .thenAnswer(inv -> List.of(new CaregiverWalletService.CaregiverPolicyConfig(
                        policyCommissionPct, policyMinWallet, Timestamp.valueOf(LocalDateTime.now()).toLocalDateTime())));
        when(jdbc.query(anyString(), any(RowMapper.class), eq(CAREGIVER_ID))).thenReturn(List.of());
    }

    @Test
    void managerCanUpdateCommissionPercentAndSplitFollowsPolicy() {
        assertThatThrownBy(() -> service.updatePolicy(caregiverActor, new CaregiverPolicyUpdateRequest(15, null)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.updatePolicy(managerActor, new CaregiverPolicyUpdateRequest(60, null)))
                .isInstanceOf(BadRequestException.class);

        policyCommissionPct = 15;
        var updated = service.updatePolicy(managerActor, new CaregiverPolicyUpdateRequest(15, 100_000L));
        assertThat(updated.commissionPercent()).isEqualTo(15);

        var split = service.calculateSplit(200_000L);
        assertThat(split.platformFeeVnd()).isEqualTo(30_000L);
        assertThat(split.caregiverNetVnd()).isEqualTo(170_000L);
    }

    @Test
    void topUpAllowsPartialBuildUpAndWithdrawOnlyAllowsExcessOverMinWallet() {
        var partialTopUp = service.topUp(caregiverActor, new WalletTopUpRequest(50_000L));
        assertThat(partialTopUp.walletBalanceVnd()).isEqualTo(50_000L);
        assertThat(partialTopUp.withdrawableAvailableVnd()).isZero();
        assertThat(partialTopUp.eligibleForJobs()).isFalse();

        var afterTopUp = service.topUp(caregiverActor, new WalletTopUpRequest(50_000L));
        assertThat(afterTopUp.walletBalanceVnd()).isEqualTo(100_000L);
        assertThat(afterTopUp.withdrawableAvailableVnd()).isZero();
        assertThat(afterTopUp.eligibleForJobs()).isTrue();

        // Trying AVAILABLE_ONLY with 100k balance fails; FULL_LOCK is also disallowed
        assertThatThrownBy(() -> service.withdraw(caregiverActor, new WalletWithdrawRequest(WithdrawMode.AVAILABLE_ONLY, 10_000L)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.withdraw(caregiverActor, new WalletWithdrawRequest(WithdrawMode.FULL_LOCK, null)))
                .isInstanceOf(ConflictException.class);

        // Settle a 180k ONLINE job (10% fee = 18k -> +162k to caregiver -> balance 262k)
        ServiceRequest job = new ServiceRequest();
        job.setId("req-1");
        job.setServiceName("Nấu ăn 2 giờ");
        job.setBookedPriceVnd(180_000L);
        job.setPaymentMethod(com.carenest.backend.enums.BookingPaymentMethod.PAY_NOW);
        long payout = service.settleCompletedJob(caregiver, job, LocalDateTime.now());
        assertThat(payout).isEqualTo(162_000L);
        assertThat(caregiver.getWalletBalanceVnd()).isEqualTo(262_000L);

        // Settling again is idempotent
        assertThat(service.settleCompletedJob(caregiver, job, LocalDateTime.now())).isZero();
        assertThat(caregiver.getWalletBalanceVnd()).isEqualTo(262_000L);

        // Withdraw available 162k -> keeps 100k minimum in wallet
        var afterAvail = service.withdraw(caregiverActor, new WalletWithdrawRequest(WithdrawMode.AVAILABLE_ONLY, 162_000L));
        assertThat(afterAvail.walletBalanceVnd()).isEqualTo(100_000L);
        assertThat(afterAvail.eligibleForJobs()).isTrue();

        // Settle a 50k DIRECT_CAREGIVER job (10% fee = 5k -> deducts -5k from wallet -> balance 95k)
        ServiceRequest directJob = new ServiceRequest();
        directJob.setId("req-2");
        directJob.setServiceName("Chăm sóc tại nhà");
        directJob.setBookedPriceVnd(50_000L);
        directJob.setPaymentMethod(com.carenest.backend.enums.BookingPaymentMethod.PAY_LATER);
        service.settleCompletedJob(caregiver, directJob, LocalDateTime.now());
        assertThat(caregiver.getWalletBalanceVnd()).isEqualTo(95_000L);
        assertThat(service.getWallet(caregiverActor).eligibleForJobs()).isFalse();
        verify(caregivers, org.mockito.Mockito.atLeast(4)).save(caregiver);
    }

    @Test
    void payLater50kJobDeducts5kCommissionFromCaregiverWalletAfterConfirmation() {
        caregiver.setWalletBalanceVnd(100_000L);

        ServiceRequest job = new ServiceRequest();
        job.setId("req-pay-later-50k");
        job.setServiceName("Chăm sóc tại nhà 1 giờ");
        job.setBookedPriceVnd(50_000L);
        job.setPaymentMethod(com.carenest.backend.enums.BookingPaymentMethod.PAY_LATER);

        LocalDateTime settledAt = LocalDateTime.now();
        long deductedFee = service.settlePayLaterPayment(caregiver, job, settledAt);

        assertThat(deductedFee).isEqualTo(5_000L);
        assertThat(caregiver.getWalletBalanceVnd()).isEqualTo(95_000L);
        assertThat(job.getPlatformFeeVnd()).isEqualTo(5_000L);
        assertThat(job.getCaregiverPayoutVnd()).isEqualTo(45_000L);
        assertThat(job.getPaidAt()).isEqualTo(settledAt);
        assertThat(job.getPayoutSettledAt()).isEqualTo(settledAt);

        // Idempotent when called again
        assertThat(service.settlePayLaterPayment(caregiver, job, settledAt.plusMinutes(1))).isZero();
        assertThat(caregiver.getWalletBalanceVnd()).isEqualTo(95_000L);

        // Rejects if wallet balance is lower than commission fee
        caregiver.setWalletBalanceVnd(3_000L);
        ServiceRequest anotherJob = new ServiceRequest();
        anotherJob.setId("req-pay-later-low-bal");
        anotherJob.setServiceName("Dọn dẹp");
        anotherJob.setBookedPriceVnd(50_000L);
        anotherJob.setPaymentMethod(com.carenest.backend.enums.BookingPaymentMethod.PAY_LATER);
        assertThatThrownBy(() -> service.settlePayLaterPayment(caregiver, anotherJob, LocalDateTime.now()))
                .isInstanceOf(ConflictException.class);
        assertThat(caregiver.getWalletBalanceVnd()).isEqualTo(3_000L);
    }
}
