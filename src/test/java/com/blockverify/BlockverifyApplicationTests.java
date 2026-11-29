package com.blockverify;

import com.blockverify.config.BlockchainProperties;
import com.blockverify.config.StorageProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class BlockverifyApplicationTests {

    @Autowired
    private StorageProperties storageProperties;

    @Autowired
    private BlockchainProperties blockchainProperties;

    @Test
    void contextLoadsAndPropertiesBind() {
        assertThat(storageProperties.getUploadDir()).endsWith("blockverify-test-uploads");
        assertThat(blockchainProperties).isNotNull();
    }
}
