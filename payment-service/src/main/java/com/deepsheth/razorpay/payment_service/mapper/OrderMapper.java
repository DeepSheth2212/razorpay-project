package com.deepsheth.razorpay.payment_service.mapper;

import com.deepsheth.razorpay.payment_service.dto.response.OrderResponse;
import com.deepsheth.razorpay.payment_service.entity.OrderRecord;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface OrderMapper {
    OrderResponse toResponse(OrderRecord order);
}
