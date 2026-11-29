package com.blockverify.blockchain;

import com.blockverify.config.BlockchainProperties;
import com.blockverify.exception.BlockchainException;
import com.blockverify.util.CryptoUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.WalletUtils;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.protocol.exceptions.ClientConnectionException;
import org.web3j.protocol.exceptions.TransactionException;
import org.web3j.tuples.generated.Tuple4;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.ReadonlyTransactionManager;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.ContractGasProvider;
import org.web3j.utils.Numeric;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.math.BigInteger;
import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Polygon Amoy / EVM implementation of {@link BlockchainService} backed by Web3j
 * and the generated {@link DocumentRegistry} contract wrapper.
 */
@Slf4j
@Service
@Profile("prod")
public class Web3jBlockchainService implements BlockchainService {

    private static final Pattern HEX_64 = Pattern.compile("^[0-9a-fA-F]{64}$");

    private final Web3j web3j;
    private final BlockchainProperties properties;
    private final CryptoUtil cryptoUtil;
    private final ContractGasProvider gasProvider;
    private final ContractLoader contractLoader;

    @Autowired
    public Web3jBlockchainService(
            Web3j web3j,
            BlockchainProperties properties,
            CryptoUtil cryptoUtil,
            ContractGasProvider gasProvider) {
        this(web3j, properties, cryptoUtil, gasProvider, DocumentRegistry::load);
    }

    Web3jBlockchainService(
            Web3j web3j,
            BlockchainProperties properties,
            CryptoUtil cryptoUtil,
            ContractGasProvider gasProvider,
            ContractLoader contractLoader) {
        this.web3j = web3j;
        this.properties = properties;
        this.cryptoUtil = cryptoUtil;
        this.gasProvider = gasProvider;
        this.contractLoader = contractLoader;
    }

    @Override
    public String authorizeInstitute(String instituteWalletAddress) {
        validateAddress(instituteWalletAddress);
        Credentials owner = loadOwnerCredentials();
        return executeWrite("authorizeInstitute", () -> {
            DocumentRegistry contract = loadSigningContract(owner);
            return contract.authorizeInstitute(instituteWalletAddress).send();
        });
    }

    @Override
    public String removeInstitute(String instituteWalletAddress) {
        validateAddress(instituteWalletAddress);
        Credentials owner = loadOwnerCredentials();
        return executeWrite("removeInstitute", () -> {
            DocumentRegistry contract = loadSigningContract(owner);
            return contract.removeInstitute(instituteWalletAddress).send();
        });
    }

    @Override
    public String issueCredential(String docHashHex, String encryptedInstitutePrivateKey) {
        byte[] hashBytes = decodeSha256Bytes32(docHashHex);
        // Decrypt private key in memory only at signing time; never store or log it.
        Credentials instituteCredentials = loadInstituteCredentials(encryptedInstitutePrivateKey);
        return executeWrite("issueCredential", () -> {
            DocumentRegistry contract = loadSigningContract(instituteCredentials);
            return contract.issueCredential(hashBytes).send();
        });
    }

    @Override
    public String revokeCredential(String docHashHex, String encryptedInstitutePrivateKey) {
        byte[] hashBytes = decodeSha256Bytes32(docHashHex);
        Credentials instituteCredentials = loadInstituteCredentials(encryptedInstitutePrivateKey);
        return executeWrite("revokeCredential", () -> {
            DocumentRegistry contract = loadSigningContract(instituteCredentials);
            return contract.revokeCredential(hashBytes).send();
        });
    }

    @Override
    public OnChainVerificationResult verifyCredential(String docHashHex) {
        byte[] hashBytes = decodeSha256Bytes32(docHashHex);
        return executeWithRetry("verifyCredential", () -> {
            TransactionManager readonly = new ReadonlyTransactionManager(web3j, requireContractAddress());
            DocumentRegistry contract = contractLoader.load(
                    requireContractAddress(), web3j, readonly, gasProvider);
            Tuple4<Boolean, Boolean, String, BigInteger> tuple = contract.verifyCredential(hashBytes).send();
            boolean exists = Boolean.TRUE.equals(tuple.component1());
            boolean revoked = Boolean.TRUE.equals(tuple.component2());
            String issuer = exists ? tuple.component3() : null;
            Instant issuedAt = (exists && tuple.component4() != null && tuple.component4().signum() > 0)
                    ? Instant.ofEpochSecond(tuple.component4().longValueExact())
                    : null;
            return new OnChainVerificationResult(exists, revoked, issuer, issuedAt);
        });
    }

    private String executeWrite(String operation, ThrowingSupplier<TransactionReceipt> call) {
        TransactionReceipt receipt = executeWithRetry(operation, call);
        if (receipt == null) {
            throw new BlockchainException("No transaction receipt returned for " + operation);
        }
        if (!receipt.isStatusOK()) {
            throw new BlockchainException(
                    "Blockchain transaction failed on-chain for " + operation
                            + " (txHash=" + receipt.getTransactionHash() + ")");
        }
        log.info("Blockchain {} succeeded (txHash={})", operation, receipt.getTransactionHash());
        return receipt.getTransactionHash();
    }

    private <T> T executeWithRetry(String operation, ThrowingSupplier<T> call) {
        int maxAttempts = Math.max(1, properties.getMaxRetries());
        long baseDelayMs = Math.max(0L, properties.getRetryDelayMs());
        Exception lastTransient = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return call.get();
            } catch (Exception ex) {
                if (isInsufficientGasOrFunds(ex)) {
                    throw new BlockchainException(
                            "Insufficient gas or wallet funds for " + operation + ": " + safeMessage(ex), ex);
                }
                if (isContractRevert(ex)) {
                    throw new BlockchainException(
                            "Smart contract reverted " + operation + ": " + safeMessage(ex), ex);
                }
                if (!isTransientFailure(ex) || attempt == maxAttempts) {
                    if (isTransientFailure(ex)) {
                        lastTransient = ex;
                        break;
                    }
                    throw new BlockchainException(
                            "Blockchain error during " + operation + ": " + safeMessage(ex), ex);
                }
                lastTransient = ex;
                log.warn("Transient RPC failure during {} (attempt {}/{}): {}",
                        operation, attempt, maxAttempts, safeMessage(ex));
                sleepBackoff(baseDelayMs * attempt);
            }
        }

        throw new BlockchainException(
                "Blockchain RPC call timed out or failed after " + maxAttempts
                        + " attempts during " + operation + ": " + safeMessage(lastTransient),
                lastTransient);
    }

    private DocumentRegistry loadSigningContract(Credentials credentials) {
        TransactionManager txManager = new RawTransactionManager(web3j, credentials, properties.getChainId());
        return contractLoader.load(requireContractAddress(), web3j, txManager, gasProvider);
    }

    private Credentials loadOwnerCredentials() {
        String ownerPk = properties.getOwnerPrivateKey();
        if (ownerPk == null || ownerPk.isBlank()) {
            throw new BlockchainException("OWNER_PRIVATE_KEY is not configured");
        }
        return Credentials.create(ownerPk.trim());
    }

    private Credentials loadInstituteCredentials(String encryptedPrivateKey) {
        if (encryptedPrivateKey == null || encryptedPrivateKey.isBlank()) {
            throw new BlockchainException("Institute signing key is missing");
        }
        String rawKey = cryptoUtil.decrypt(encryptedPrivateKey);
        return Credentials.create(rawKey);
    }

    private String requireContractAddress() {
        String address = properties.getContractAddress();
        if (address == null || address.isBlank() || !WalletUtils.isValidAddress(address.trim())) {
            throw new BlockchainException("CONTRACT_ADDRESS is missing or invalid");
        }
        return address.trim();
    }

    private void validateAddress(String walletAddress) {
        if (walletAddress == null || !WalletUtils.isValidAddress(walletAddress.trim())) {
            throw new BlockchainException("Invalid Ethereum wallet address: " + walletAddress);
        }
    }

    private byte[] decodeSha256Bytes32(String docHashHex) {
        if (docHashHex == null) {
            throw new BlockchainException("Document hash must not be null");
        }
        String normalized = docHashHex.trim();
        if (normalized.startsWith("0x") || normalized.startsWith("0X")) {
            normalized = normalized.substring(2);
        }
        if (!HEX_64.matcher(normalized).matches()) {
            throw new BlockchainException("Document hash must be a 64-character hex SHA-256 digest");
        }
        return Numeric.hexStringToByteArray(normalized);
    }

    private boolean isInsufficientGasOrFunds(Throwable ex) {
        String msg = fullLowercaseMessage(ex);
        return msg.contains("insufficient funds")
                || msg.contains("gas required exceeds allowance")
                || msg.contains("intrinsic gas too low")
                || msg.contains("transaction underpriced")
                || msg.contains("max fee per gas less than block base fee");
    }

    private boolean isContractRevert(Throwable ex) {
        if (ex instanceof TransactionException) {
            return true;
        }
        String msg = fullLowercaseMessage(ex);
        return msg.contains("execution reverted") || msg.contains("revert");
    }

    private boolean isTransientFailure(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            if (cursor instanceof SocketTimeoutException
                    || cursor instanceof InterruptedIOException
                    || cursor instanceof ClientConnectionException
                    || cursor instanceof IOException) {
                return true;
            }
            cursor = cursor.getCause();
        }
        String msg = fullLowercaseMessage(ex);
        return msg.contains("timeout")
                || msg.contains("timed out")
                || msg.contains("429")
                || msg.contains("502")
                || msg.contains("503")
                || msg.contains("504")
                || msg.contains("connection reset");
    }

    private String fullLowercaseMessage(Throwable ex) {
        StringBuilder sb = new StringBuilder();
        Throwable cursor = ex;
        while (cursor != null) {
            if (cursor.getMessage() != null) {
                sb.append(cursor.getMessage().toLowerCase(Locale.ROOT)).append(' ');
            }
            cursor = cursor.getCause();
        }
        return sb.toString();
    }

    private String safeMessage(Throwable ex) {
        return ex != null && ex.getMessage() != null ? ex.getMessage() : "unknown error";
    }

    private void sleepBackoff(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new BlockchainException("Interrupted while retrying blockchain call", ie);
        }
    }

    @FunctionalInterface
    interface ThrowingSupplier<T> {
        T get() throws Exception;
    }

    @FunctionalInterface
    interface ContractLoader {
        DocumentRegistry load(
                String contractAddress,
                Web3j web3j,
                TransactionManager transactionManager,
                ContractGasProvider gasProvider);
    }
}
