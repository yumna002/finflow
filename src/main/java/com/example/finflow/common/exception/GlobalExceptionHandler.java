package com.example.finflow.common.exception;

import com.example.finflow.modules.auth.AuthException;
import com.example.finflow.common.response.ApiResponse;
import com.example.finflow.modules.transaction.TransactionException;
import com.example.finflow.modules.transfer.TransferException;
import com.example.finflow.modules.wallet.WalletException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;



@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AuthException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthException(AuthException exception) {
        return ResponseEntity
            .status(exception.getStatus())
            .body(new ApiResponse<>(exception.getStatus().value(), exception.getMessage(), null));
    }

    @ExceptionHandler(WalletException.class)
    public ResponseEntity<ApiResponse<Void>> handleWalletException(WalletException exception) {
        return ResponseEntity
            .status(exception.getStatus())
            .body(new ApiResponse<>(exception.getStatus().value(), exception.getMessage(), null));
    }

    @ExceptionHandler(TransactionException.class)
    public ResponseEntity<ApiResponse<Void>> handleTransactionException(TransactionException exception) {
        return ResponseEntity
            .status(exception.getStatus())
            .body(new ApiResponse<>(exception.getStatus().value(), exception.getMessage(), null));
    }

    @ExceptionHandler(TransferException.class)
    public ResponseEntity<ApiResponse<Void>> handleTransferException(TransferException exception) {
        return ResponseEntity
            .status(exception.getStatus())
            .body(new ApiResponse<>(exception.getStatus().value(), exception.getMessage(), null));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrityViolation() {
        return ResponseEntity
            .status(HttpStatus.CONFLICT)
            .body(new ApiResponse<>(HttpStatus.CONFLICT.value(), "Resource already exists", null));
    }

    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        ConstraintViolationException.class,
        HttpMessageNotReadableException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleValidationException() {
        return ResponseEntity
            .badRequest()
            .body(new ApiResponse<>(HttpStatus.BAD_REQUEST.value(), "Invalid request", null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleException(Exception exception) {
        ApiResponse<Void> response = new ApiResponse<>(
            HttpStatus.INTERNAL_SERVER_ERROR.value(),
            "Internal server error",
            null
        );

        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(response);
    }
}
