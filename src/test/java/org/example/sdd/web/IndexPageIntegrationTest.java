package org.example.sdd.web;

import org.example.sdd.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class IndexPageIntegrationTest {

    @LocalServerPort
    private int port;

    @Test
    void rootPage_isReachable_andIncludesChartCanvas() {
        String body = RestClient.create()
                .get()
                .uri("http://localhost:" + port + "/")
                .retrieve()
                .body(String.class);

        assertThat(body).isNotNull();
        assertThat(body).contains("<canvas id=\"chart\"");
    }
}
