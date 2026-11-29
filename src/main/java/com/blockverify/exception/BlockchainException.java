package com.blockverify.exception;

/**
 * Thrown when an on-chain transaction or RPC call fails.
 */
public class BlockchainException extends RuntimeException {

    public BlockchainException(String message) {
        super(message);
    }

    public BlockchainException(String message, Throwable cause) {
        super(message, cause);
    }
}
