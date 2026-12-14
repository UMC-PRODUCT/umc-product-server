package com.umc.product.recruiting.adapter.in.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.firebase.messaging.FirebaseMessaging;
import com.umc.product.global.security.JwtTokenProvider;
import com.umc.product.storage.application.port.out.StoragePort;
import com.umc.product.support.TestContainersConfig;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.main.banner-mode=off",
        "spring.graphql.schema.introspection.enabled=true",
        "jwt.access-token-secret=task11-access-secret-000000000000000001",
        "jwt.refresh-token-secret=task11-refresh-secret-0000000000000001",
        "jwt.oauth-verification-token-secret=task11-oauth-secret-000000000000001",
        "jwt.email-verification-token-secret=task11-email-secret-000000000000001",
        "jwt.sso-login-token-secret=task11-sso-secret-000000000000000001"
    }
)
@ActiveProfiles("test")
@Import(TestContainersConfig.class)
@Testcontainers
class RecruitingGraphQlRandomPortIntegrationTest {

    private static final Long MEMBER_ID = 200L;

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JwtTokenProvider jwtTokenProvider;

    @Autowired
    ObjectMapper objectMapper;

    @MockitoBean
    JavaMailSender mailSender;

    @MockitoBean
    FirebaseMessaging firebaseMessaging;

    @MockitoBean
    StoragePort storagePort;

    @Test
    @DisplayName("실제 GraphQL HTTP는 제거된 anonymous credential Query를 거부한다")
    void 실제_GraphQL_HTTP는_제거된_anonymous_credential_Query를_거부한다() throws Exception {
        ResponseEntity<String> response = post("""
            query {
              recruitingApplicationResult(
                applicationNo: "legacy",
                applicantIdentityKey: "legacy"
              ) { status }
            }
            """, false);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = objectMapper.readTree(response.getBody());
        assertThat(body.has("data")).isFalse();
        assertThat(body.path("errors").toString()).contains("recruitingApplicationResult");
    }

    private ResponseEntity<String> post(String query, boolean authenticated) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (authenticated) {
            headers.setBearerAuth(jwtTokenProvider.createAccessToken(MEMBER_ID, List.of("MEMBER")));
        }
        String body = objectMapper.writeValueAsString(Map.of("query", query));
        return restTemplate.exchange("/graphql", HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
    }
}
