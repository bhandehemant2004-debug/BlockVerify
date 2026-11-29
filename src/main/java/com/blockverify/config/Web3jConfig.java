package com.blockverify.config;

import okhttp3.OkHttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.gas.ContractGasProvider;
import org.web3j.tx.gas.StaticGasProvider;

import java.math.BigInteger;
import java.time.Duration;

/**
 * Web3j client and gas provider configuration for the {@code prod} blockchain profile.
 */
@Configuration
@Profile("prod")
public class Web3jConfig {

    private static final BigInteger GWEI_TO_WEI = BigInteger.valueOf(1_000_000_000L);

    @Bean(destroyMethod = "shutdown")
    public Web3j web3j(BlockchainProperties properties) {
        String rpcUrl = properties.getRpcUrl();
        if (rpcUrl == null || rpcUrl.isBlank()) {
            throw new IllegalStateException("BLOCKCHAIN_RPC_URL must be configured when prod profile is active");
        }
        String contractAddress = properties.getContractAddress();
        if (contractAddress == null || contractAddress.isBlank()) {
            throw new IllegalStateException("CONTRACT_ADDRESS must be configured when prod profile is active");
        }

        Duration timeout = Duration.ofSeconds(Math.max(1L, properties.getRpcTimeoutSeconds()));
        OkHttpClient httpClient = new OkHttpClient.Builder()
                .connectTimeout(timeout)
                .readTimeout(timeout)
                .writeTimeout(timeout)
                .build();

        return Web3j.build(new HttpService(rpcUrl.trim(), httpClient, false));
    }

    @Bean
    public ContractGasProvider contractGasProvider(BlockchainProperties properties) {
        BigInteger gasPrice = BigInteger.valueOf(properties.getGasPriceGwei()).multiply(GWEI_TO_WEI);
        BigInteger gasLimit = BigInteger.valueOf(properties.getGasLimit());
        return new StaticGasProvider(gasPrice, gasLimit);
    }
}
