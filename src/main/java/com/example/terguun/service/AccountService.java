package com.example.terguun.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.example.terguun.dto.AccountDto;
import com.example.terguun.exception.ResourceNotFoundException;
import com.example.terguun.model.Account;
import com.example.terguun.repository.AccountRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;

    public List<AccountDto> getAll() {
        return accountRepository.findAll(Sort.by(Sort.Direction.DESC, "createdOn")).stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public AccountDto getById(String id) {
        return toDto(findEntity(id));
    }

    private Account findEntity(String id) {
        return accountRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Account олдсонгүй, id: " + id));
    }

    private AccountDto toDto(Account account) {
        return AccountDto.builder()
                .accountId(account.getAccountId())
                .branchId(account.getBranchId())
                .productId(account.getProductId())
                .clientId(account.getClientId())
                .accountType(account.getAccountType())
                .accountStatus(account.getAccountStatus())
                .statusDate(account.getStatusDate())
                .openDate(account.getOpenDate())
                .balance(account.getBalance())
                .frozenAmount(account.getFrozenAmount())
                .interestRate(account.getInterestRate())
                .excessRate(account.getExcessRate())
                .term(account.getTerm())
                .matureDate(account.getMatureDate())
                .contractId(account.getContractId())
                .numOwners(account.getNumOwners())
                .glPointerId(account.getGlPointerId())
                .installmentTypeId(account.getInstallmentTypeId())
                .appliedAmount(account.getAppliedAmount())
                .sanctionDate(account.getSanctionDate())
                .sanctionInfo(account.getSanctionInfo())
                .grantedAmount(account.getGrantedAmount())
                .grantedBy(account.getGrantedBy())
                .disbursedAmount(account.getDisbursedAmount())
                .disbursedDate(account.getDisbursedDate())
                .cumulativePenPaid(account.getCumulativePenPaid())
                .cumulativeIntPaid(account.getCumulativeIntPaid())
                .cumulativePriPaid(account.getCumulativePriPaid())
                .overduePrincipal(account.getOverduePrincipal())
                .overdueDays(account.getOverdueDays())
                .accruedPenalty(account.getAccruedPenalty())
                .accruedInterest(account.getAccruedInterest())
                .intEffDate(account.getIntEffDate())
                .interestBalance(account.getInterestBalance())
                .penaltyBalance(account.getPenaltyBalance())
                .lastTrxDate(account.getLastTrxDate())
                .lastSerialId(account.getLastSerialId())
                .closeReasonId(account.getCloseReasonId())
                .isLocked(account.getIsLocked())
                .lockedBy(account.getLockedBy())
                .createdOn(account.getCreatedOn())
                .createdBy(account.getCreatedBy())
                .modifiedOn(account.getModifiedOn())
                .modifiedBy(account.getModifiedBy())
                .build();
    }
}
