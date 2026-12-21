package com.example.terguun.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.example.terguun.dto.CollateralDetailDto;
import com.example.terguun.exception.ResourceNotFoundException;
import com.example.terguun.model.CollateralDetail;
import com.example.terguun.repository.CollateralDetailRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CollateralDetailService {

    private final CollateralDetailRepository collateralDetailRepository;

    public List<CollateralDetailDto> getAll() {
        return collateralDetailRepository.findAll().stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    
    public CollateralDetailDto getById(Long id) {
        return toDto(findEntity(id));
    }

    private CollateralDetail findEntity(Long id) {
        return collateralDetailRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("CollateralDetail олдсонгүй, id: " + id));
    }

    private CollateralDetailDto toDto(CollateralDetail collateralDetail) {
        return CollateralDetailDto.builder()
                .serialId(collateralDetail.getSerialId())
                .branchId(collateralDetail.getBranchId())
                .clientId(collateralDetail.getClientId())
                .collateralTypeId(collateralDetail.getCollateralTypeId())
                .collateralName(collateralDetail.getCollateralName())
                .registrationId(collateralDetail.getRegistrationId())
                .licenseId(collateralDetail.getLicenseId())
                .registrationOrgName(collateralDetail.getRegistrationOrgName())
                .size(collateralDetail.getSize())
                .location(collateralDetail.getLocation())
                .description(collateralDetail.getDescription())
                .makeDate(collateralDetail.getMakeDate())
                .coFounder(collateralDetail.getCoFounder())
                .coFoundersName(collateralDetail.getCoFoundersName())
                .manufacture(collateralDetail.getManufacture())
                .shaftId(collateralDetail.getShaftId())
                .dedication(collateralDetail.getDedication())
                .mark(collateralDetail.getMark())
                .color(collateralDetail.getColor())
                .valuer(collateralDetail.getValuer())
                .valuedDate(collateralDetail.getValuedDate())
                .collateralValue(collateralDetail.getCollateralValue())
                .marketValue(collateralDetail.getMarketValue())
                .forcedSaleValue(collateralDetail.getForcedSaleValue())
                .createdOn(collateralDetail.getCreatedOn())
                .createdBy(collateralDetail.getCreatedBy())
                .modifiedOn(collateralDetail.getModifiedOn())
                .modifiedBy(collateralDetail.getModifiedBy())
                .build();
    }
}
