package com.example.finflow.modules.transfer.mapper;

import com.example.finflow.modules.transfer.dto.response.TransferResponse;
import com.example.finflow.modules.transfer.entity.Transfer;
import org.springframework.stereotype.Component;

//map transfer entities into API response DTOs
@Component
public class TransferMapper {

    //map participants and transfer details into the response shape
    public TransferResponse toResponse(Transfer transfer) {
        return new TransferResponse(
            transfer.getReference(),
            transfer.getSenderWallet().getUser().getId(),
            transfer.getReceiverWallet().getUser().getId(),
            transfer.getAmount(),
            transfer.getCurrency(),
            transfer.getTransferStatus(),
            transfer.getCreatedAt(),
            transfer.getUpdatedAt()
        );
    }
}
