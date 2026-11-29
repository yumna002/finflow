package com.example.finflow.modules.transfer;

import org.springframework.http.HttpStatus;

//represent an expected transfer operation error with its HTTP status
public class TransferException extends RuntimeException {

    private final HttpStatus status;

    //create a transfer error for API response handling
    public TransferException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    //return the HTTP status associated with this transfer error
    public HttpStatus getStatus() {
        return status;
    }
}
