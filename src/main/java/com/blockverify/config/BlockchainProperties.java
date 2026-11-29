package com.blockverify.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for Polygon Amoy blockchain connectivity and contract interaction.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.blockchain")
public class BlockchainProperties {

    /** JSON-RPC endpoint URL (e.g. Polygon Amoy RPC). */
    private String rpcUrl = "";

    /** Deployed DocumentRegistry smart contract address. */
    private String contractAddress = "";

    /** Admin/deployer wallet private key used for on-chain institute authorization. */
    private String ownerPrivateKey = "";

    /** EVM chain ID (Polygon Amoy = 80002). */
    private long chainId = 80002L;

    /** Gas price in Gwei for legacy/static gas provider on Polygon Amoy. */
    private long gasPriceGwei = 35L;

    /** Gas limit per contract write transaction. */
    private long gasLimit = 300_000L;

    /** HTTP client timeout in seconds for JSON-RPC calls. */
    private long rpcTimeoutSeconds = 20L;

    /** Maximum attempts for transient RPC timeout/network errors. */
    private int maxRetries = 3;

    /** Base backoff delay in milliseconds between retries. */
    private long retryDelayMs = 500L;
}
