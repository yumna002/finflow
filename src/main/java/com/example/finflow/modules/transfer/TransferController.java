package com.example.finflow.modules.transfer;

import com.example.finflow.common.response.ApiResponse;
import com.example.finflow.modules.transfer.dto.request.CreateTransferRequest;
import com.example.finflow.modules.transfer.dto.response.TransferResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

//expose authenticated transfer operations
@RestController
@RequestMapping("/api/v1/transfers")
@SecurityRequirement(name = "bearerAuth")
public class TransferController {

    private final TransferService transferService;

    //receive the transfer service used by controller endpoints
    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    //create a transfer and return the completed transfer response
    @PostMapping
    public ResponseEntity<ApiResponse<TransferResponse>> createTransfer(
        @Valid @RequestBody CreateTransferRequest request
    ) {
        TransferResponse transfer = transferService.createTransfer(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(
            ApiResponse.success(HttpStatus.CREATED.value(), "Transfer created", transfer)
        );
    }

    //retrieve a transfer by its unique reference
    @GetMapping("/{reference}")
    public ResponseEntity<ApiResponse<TransferResponse>> getTransfer(
        @PathVariable String reference
    ) {
        TransferResponse transfer = transferService.getTransfer(reference);
        return ResponseEntity.ok(
            ApiResponse.success(HttpStatus.OK.value(), "Transfer retrieved", transfer)
        );
    }

    //retrieve the authenticated user's transfers with newest-first default ordering
    @GetMapping
    public ResponseEntity<ApiResponse<Page<TransferResponse>>> getTransferHistory(
        @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Page<TransferResponse> transfers = transferService.getTransferHistory(pageable);
        return ResponseEntity.ok(
            ApiResponse.success(HttpStatus.OK.value(), "Transfer history retrieved", transfers)
        );
    }
}
