package com.blockverify.blockchain;

/**
 * Abstraction for all DocumentRegistry smart contract interactions.
 * Implementations are selected by Spring profile (mock for dev/test, Web3j for prod).
 */
public interface BlockchainService {

    /**
     * Authorizes an institute wallet on-chain using the admin/owner wallet.
     *
     * @return transaction hash
     */
    String authorizeInstitute(String instituteWalletAddress);

    /**
     * Removes an institute's on-chain authorization using the admin/owner wallet.
     *
     * @return transaction hash
     */
    String removeInstitute(String instituteWalletAddress);

    /**
     * Records a document SHA-256 hash on-chain, decrypting the institute's AES-encrypted
     * private key in memory only at signing time.
     *
     * @return transaction hash
     */
    String issueCredential(String docHashHex, String encryptedInstitutePrivateKey);

    /**
     * Revokes a previously issued document hash on-chain, decrypting the original issuer's
     * AES-encrypted private key in memory only at signing time.
     *
     * @return transaction hash
     */
    String revokeCredential(String docHashHex, String encryptedInstitutePrivateKey);

    /**
     * Queries on-chain credential state for a document SHA-256 hash.
     */
    OnChainVerificationResult verifyCredential(String docHashHex);
}
