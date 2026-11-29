package com.example.finflow.modules.transfer;

import com.example.finflow.modules.transfer.dto.request.CreateTransferRequest;
import com.example.finflow.modules.transfer.dto.response.TransferResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

//define transfer operations available to the API
public interface TransferService {

    //create a transfer from the authenticated user to another wallet owner
    TransferResponse createTransfer(CreateTransferRequest request);

    //retrieve a transfer when the authenticated user is one of its participants
    TransferResponse getTransfer(String reference);

    //retrieve transfers involving the authenticated user
    Page<TransferResponse> getTransferHistory(Pageable pageable);
}
