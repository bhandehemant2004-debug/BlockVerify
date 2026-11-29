package com.blockverify.blockchain;

import com.blockverify.config.BlockchainProperties;
import com.blockverify.config.CryptoProperties;
import com.blockverify.exception.BlockchainException;
import com.blockverify.util.CryptoUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.ECKeyPair;
import org.web3j.crypto.Keys;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.RemoteFunctionCall;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.tuples.generated.Tuple4;
import org.web3j.tx.ReadonlyTransactionManager;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.ContractGasProvider;
import org.web3j.tx.gas.StaticGasProvider;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class Web3jBlockchainServiceTest {

    @Mock
    private Web3j web3j;

    @Mock
    private DocumentRegistry mockContract;

    private BlockchainProperties properties;
    private CryptoUtil cryptoUtil;
    private ContractGasProvider gasProvider;
    private AtomicReference<TransactionManager> capturedTxManager;
    private Web3jBlockchainService service;

    private String ownerAddress;
    private String instituteAddress;
    private String encryptedInstitutePk;

    @BeforeEach
    void setUp() throws Exception {
        ECKeyPair ownerPair = Keys.createEcKeyPair();
        ECKeyPair instPair = Keys.createEcKeyPair();
        ownerAddress = Keys.toChecksumAddress(Keys.getAddress(ownerPair));
        instituteAddress = Keys.toChecksumAddress(Keys.getAddress(instPair));

        CryptoProperties cryptoProps = new CryptoProperties();
        cryptoProps.setAesMasterKey(Base64.getEncoder().encodeToString(new byte[32]));
        cryptoUtil = new CryptoUtil(cryptoProps);
        cryptoUtil.init();

        String rawInstPk = Numeric.toHexStringNoPrefixZeroPadded(instPair.getPrivateKey(), 64);
        encryptedInstitutePk = cryptoUtil.encrypt(rawInstPk);

        properties = new BlockchainProperties();
        properties.setContractAddress("0x1111111111111111111111111111111111111111");
        properties.setOwnerPrivateKey(Numeric.toHexStringNoPrefixZeroPadded(ownerPair.getPrivateKey(), 64));
        properties.setChainId(80002L);
        properties.setMaxRetries(3);
        properties.setRetryDelayMs(1L);

        gasProvider = new StaticGasProvider(BigInteger.valueOf(35_000_000_000L), BigInteger.valueOf(300_000L));
        capturedTxManager = new AtomicReference<>();

        service = new Web3jBlockchainService(
                web3j,
                properties,
                cryptoUtil,
                gasProvider,
                (address, w3, txManager, gp) -> {
                    capturedTxManager.set(txManager);
                    return mockContract;
                }
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void authorizeInstituteUsesOwnerCredentialsAndReturnsTxHash() throws Exception {
        RemoteFunctionCall<TransactionReceipt> call = mock(RemoteFunctionCall.class);
        TransactionReceipt receipt = okReceipt("0xabc123");
        when(mockContract.authorizeInstitute(instituteAddress)).thenReturn(call);
        when(call.send()).thenReturn(receipt);

        String txHash = service.authorizeInstitute(instituteAddress);

        assertThat(txHash).isEqualTo("0xabc123");
        assertThat(capturedTxManager.get().getFromAddress()).isEqualToIgnoringCase(ownerAddress);
    }

    @Test
    @SuppressWarnings("unchecked")
    void issueAndRevokeCredentialDecryptInstituteKeyInMemory() throws Exception {
        String docHash = "ab".repeat(32);
        byte[] expectedBytes = Numeric.hexStringToByteArray(docHash);

        RemoteFunctionCall<TransactionReceipt> issueCall = mock(RemoteFunctionCall.class);
        when(mockContract.issueCredential(expectedBytes)).thenReturn(issueCall);
        when(issueCall.send()).thenReturn(okReceipt("0xissue1"));

        String issueTx = service.issueCredential(docHash, encryptedInstitutePk);
        assertThat(issueTx).isEqualTo("0xissue1");
        assertThat(capturedTxManager.get().getFromAddress()).isEqualToIgnoringCase(instituteAddress);

        RemoteFunctionCall<TransactionReceipt> revokeCall = mock(RemoteFunctionCall.class);
        when(mockContract.revokeCredential(expectedBytes)).thenReturn(revokeCall);
        when(revokeCall.send()).thenReturn(okReceipt("0xrevoke1"));

        String revokeTx = service.revokeCredential(docHash, encryptedInstitutePk);
        assertThat(revokeTx).isEqualTo("0xrevoke1");
        assertThat(capturedTxManager.get().getFromAddress()).isEqualToIgnoringCase(instituteAddress);
    }

    @Test
    @SuppressWarnings("unchecked")
    void verifyCredentialUsesReadonlyTransactionManager() throws Exception {
        String docHash = "cd".repeat(32);
        RemoteFunctionCall<Tuple4<Boolean, Boolean, String, BigInteger>> call = mock(RemoteFunctionCall.class);
        when(mockContract.verifyCredential(any(byte[].class))).thenReturn(call);
        when(call.send()).thenReturn(new Tuple4<>(
                Boolean.TRUE,
                Boolean.FALSE,
                instituteAddress,
                BigInteger.valueOf(1795169700L)));

        OnChainVerificationResult result = service.verifyCredential(docHash);

        assertThat(capturedTxManager.get()).isInstanceOf(ReadonlyTransactionManager.class);
        assertThat(result.exists()).isTrue();
        assertThat(result.revoked()).isFalse();
        assertThat(result.issuer()).isEqualToIgnoringCase(instituteAddress);
        assertThat(result.issuedAt()).isEqualTo(Instant.ofEpochSecond(1795169700L));
    }

    @Test
    @SuppressWarnings("unchecked")
    void retriesOnTransientTimeoutAndSucceeds() throws Exception {
        RemoteFunctionCall<TransactionReceipt> call = mock(RemoteFunctionCall.class);
        when(mockContract.authorizeInstitute(instituteAddress)).thenReturn(call);
        when(call.send())
                .thenThrow(new SocketTimeoutException("RPC read timed out"))
                .thenReturn(okReceipt("0xretryok"));

        String txHash = service.authorizeInstitute(instituteAddress);

        assertThat(txHash).isEqualTo("0xretryok");
        verify(call, times(2)).send();
    }

    @Test
    @SuppressWarnings("unchecked")
    void throwsClearErrorAfterTimeoutRetriesExhausted() throws Exception {
        RemoteFunctionCall<TransactionReceipt> call = mock(RemoteFunctionCall.class);
        when(mockContract.authorizeInstitute(instituteAddress)).thenReturn(call);
        when(call.send()).thenThrow(new SocketTimeoutException("RPC read timed out"));

        assertThatThrownBy(() -> service.authorizeInstitute(instituteAddress))
                .isInstanceOf(BlockchainException.class)
                .hasMessageContaining("timed out")
                .hasMessageContaining("3 attempts");
        verify(call, times(3)).send();
    }

    @Test
    @SuppressWarnings("unchecked")
    void insufficientGasDoesNotRetryAndThrowsClearError() throws Exception {
        String docHash = "ef".repeat(32);
        RemoteFunctionCall<TransactionReceipt> call = mock(RemoteFunctionCall.class);
        when(mockContract.issueCredential(any(byte[].class))).thenReturn(call);
        when(call.send()).thenThrow(new RuntimeException("insufficient funds for gas * price + value"));

        assertThatThrownBy(() -> service.issueCredential(docHash, encryptedInstitutePk))
                .isInstanceOf(BlockchainException.class)
                .hasMessageContaining("Insufficient gas or wallet funds");
        verify(call, times(1)).send();
    }

    @Test
    @SuppressWarnings("unchecked")
    void failedReceiptStatusThrowsBlockchainException() throws Exception {
        RemoteFunctionCall<TransactionReceipt> call = mock(RemoteFunctionCall.class);
        TransactionReceipt failed = new TransactionReceipt();
        failed.setTransactionHash("0xdeadbeef");
        failed.setStatus("0x0");
        when(mockContract.authorizeInstitute(instituteAddress)).thenReturn(call);
        when(call.send()).thenReturn(failed);

        assertThatThrownBy(() -> service.authorizeInstitute(instituteAddress))
                .isInstanceOf(BlockchainException.class)
                .hasMessageContaining("0xdeadbeef");
    }

    private TransactionReceipt okReceipt(String txHash) {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setTransactionHash(txHash);
        receipt.setStatus("0x1");
        return receipt;
    }
}
