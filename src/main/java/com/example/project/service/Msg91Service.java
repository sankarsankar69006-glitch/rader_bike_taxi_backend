
package com.example.project.service;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

@Service
public class Msg91Service {

    private static final Logger logger =
            LoggerFactory.getLogger(Msg91Service.class);

    @Value("${msg91.authkey:}")
    private String authKey;

    private final RestTemplate restTemplate = new RestTemplate();

    public String verifyAccessToken(String accessToken) {

        if (accessToken == null || accessToken.isBlank()) {
            throw new RuntimeException(
                    "MSG91 access token is required!");
        }

        if (authKey == null || authKey.isBlank()) {
            throw new RuntimeException(
                    "MSG91 AuthKey is missing in backend configuration!");
        }

        String url =
                "https://api.msg91.com/api/v5/widget/verifyAccessToken";

        HttpHeaders headers = new HttpHeaders();
        headers.set("authkey", authKey.trim());
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));

        Map<String, String> requestBody =
                Map.of("access-token", accessToken.trim());

        HttpEntity<Map<String, String>> request =
                new HttpEntity<>(requestBody, headers);

        try {

            ResponseEntity<Map> response = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    request,
                    Map.class
            );

            Map<?, ?> body = response.getBody();

            if (body == null) {
                throw new RuntimeException(
                        "Empty response from MSG91!");
            }

            Object type = body.get("type");
            Object message = body.get("message");

            if (type != null
                    && "success".equalsIgnoreCase(type.toString())
                    && message != null
                    && !message.toString().isBlank()) {

                logger.info("MSG91 access token verified successfully.");

                return message.toString().trim();
            }

            logger.warn("MSG91 access token verification failed.");

            throw new RuntimeException(
                    "MSG91 token verification failed!");

        } catch (HttpStatusCodeException e) {

            logger.error(
                    "MSG91 HTTP verification error: {}",
                    e.getStatusCode()
            );

            throw new RuntimeException(
                    "MSG91 server rejected token verification. HTTP "
                            + e.getStatusCode()
            );

        } catch (RuntimeException e) {
            throw e;

        } catch (Exception e) {

            logger.error(
                    "MSG91 verification connection error", e);

            throw new RuntimeException(
                    "Unable to connect to MSG91. Please try again.");
        }
    }
}
