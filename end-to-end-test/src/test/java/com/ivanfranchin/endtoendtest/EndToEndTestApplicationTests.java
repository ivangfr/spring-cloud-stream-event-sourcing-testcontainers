package com.ivanfranchin.endtoendtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.ivanfranchin.endtoendtest.dto.CreateUserRequest;
import com.ivanfranchin.endtoendtest.dto.MessageError;
import com.ivanfranchin.endtoendtest.dto.UpdateUserRequest;
import com.ivanfranchin.endtoendtest.dto.UserEventResponse;
import com.ivanfranchin.endtoendtest.dto.UserResponse;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

@AutoConfigureRestTestClient
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class EndToEndTestApplicationTests extends AbstractTestcontainers {

  private static final Logger log = LoggerFactory.getLogger(EndToEndTestApplicationTests.class);

  @Autowired private RestTestClient restTestClient;

  /*
   * GET /api/users
   * ============== */

  @Test
  @Order(1)
  void testGetUsersWhenThereIsNone() {
    URI userServiceUri = URI.create(String.format("%s/users", USER_SERVICE_API_URL));
    UserResponse[] userResponses =
        restTestClient
            .get()
            .uri(userServiceUri)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(UserResponse[].class)
            .returnResult()
            .getResponseBody();

    assertThat(userResponses).isNotNull();
    assertThat(userResponses).isEmpty();
  }

  /*
   * GET /api/users/{id}
   * =================== */

  @Test
  @Order(2)
  void testGetUserWhenNonExistent() {
    URI userServiceUri = URI.create(String.format("%s/users/%s", USER_SERVICE_API_URL, 1L));
    MessageError messageError =
        restTestClient
            .get()
            .uri(userServiceUri)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(MessageError.class)
            .returnResult()
            .getResponseBody();

    assertThat(messageError).isNotNull();
    assertThat(messageError.timestamp()).isNotEmpty();
    assertThat(messageError.status()).isEqualTo(404);
    assertThat(messageError.error()).isEqualTo("Not Found");
    assertThat(messageError.message()).isEqualTo("User with id '1' doesn't exist.");
    assertThat(messageError.path()).isEqualTo("/api/users/1");
    assertThat(messageError.errors()).isNull();
  }

  /*
   * POST /api/users
   * =============== */

  @Test
  @Order(3)
  void testCreateUser() {
    CreateUserRequest createUserRequest = new CreateUserRequest("email@test", "fullName", true);
    URI userServiceUri = URI.create(String.format("%s/users", USER_SERVICE_API_URL));
    UserResponse userResponse =
        restTestClient
            .post()
            .uri(userServiceUri)
            .contentType(MediaType.APPLICATION_JSON)
            .body(createUserRequest)
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(UserResponse.class)
            .returnResult()
            .getResponseBody();

    assertThat(userResponse).isNotNull();
    assertThat(userResponse.id()).isEqualTo(1L);
    assertThat(userResponse.email()).isEqualTo(createUserRequest.email());
    assertThat(userResponse.fullName()).isEqualTo(createUserRequest.fullName());
    assertThat(userResponse.active()).isEqualTo(createUserRequest.active());

    await()
        .atMost(AT_MOST_DURATION)
        .pollInterval(POLL_INTERVAL_DURATION)
        .untilAsserted(() -> {
          log.info("Waiting for event-service to receive the message and process ...");
          UserEventResponse[] userEventResponses = getUserEventResponses(1L);
          assertThat(userEventResponses.length).isEqualTo(1);
          assertThat(userEventResponses[0].type()).isEqualTo("CREATED");
        });
  }

  /*
   * PUT /api/users/{id}
   * =================== */

  @Test
  @Order(4)
  void testUpdateUser() {
    Long userId = 1L;
    UpdateUserRequest updateUserRequest = new UpdateUserRequest(null, null, false);
    URI userServiceUri = URI.create(String.format("%s/users/%s", USER_SERVICE_API_URL, userId));
    UserResponse userResponse =
        restTestClient
            .put()
            .uri(userServiceUri)
            .contentType(MediaType.APPLICATION_JSON)
            .body(updateUserRequest)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(UserResponse.class)
            .returnResult()
            .getResponseBody();

    assertThat(userResponse).isNotNull();
    assertThat(userResponse.id()).isEqualTo(userId);
    assertThat(userResponse.email()).isEqualTo("email@test");
    assertThat(userResponse.fullName()).isEqualTo("fullName");
    assertThat(userResponse.active()).isEqualTo(updateUserRequest.active());

    await()
        .atMost(AT_MOST_DURATION)
        .pollInterval(POLL_INTERVAL_DURATION)
        .untilAsserted(() -> {
          log.info("Waiting for event-service to receive the message and process ...");
          UserEventResponse[] userEventResponses = getUserEventResponses(userId);
          assertThat(userEventResponses.length).isEqualTo(2);
          assertThat(userEventResponses[1].type()).isEqualTo("UPDATED");
        });
  }

  @Test
  @Order(5)
  void testUpdateUserWhenNonExistent() {
    UpdateUserRequest updateUserRequest = new UpdateUserRequest("email@test", "fullName", true);
    URI userServiceUri = URI.create(String.format("%s/users/%s", USER_SERVICE_API_URL, 2L));
    MessageError messageError =
        restTestClient
            .put()
            .uri(userServiceUri)
            .contentType(MediaType.APPLICATION_JSON)
            .body(updateUserRequest)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(MessageError.class)
            .returnResult()
            .getResponseBody();

    assertThat(messageError).isNotNull();
    assertThat(messageError.timestamp()).isNotEmpty();
    assertThat(messageError.status()).isEqualTo(404);
    assertThat(messageError.error()).isEqualTo("Not Found");
    assertThat(messageError.message()).isEqualTo("User with id '2' doesn't exist.");
    assertThat(messageError.path()).isEqualTo("/api/users/2");
    assertThat(messageError.errors()).isNull();
  }

  /*
   * DELETE /api/users/{id}
   * ====================== */

  @Test
  @Order(6)
  void testDeleteUser() {
    Long userId = 1L;
    URI userServiceUri = URI.create(String.format("%s/users/%s", USER_SERVICE_API_URL, userId));
    byte[] responseBody =
        restTestClient
            .delete()
            .uri(userServiceUri)
            .exchange()
            .expectStatus()
            .isNoContent()
            .expectBody()
            .returnResult()
            .getResponseBody();

    assertThat(responseBody).isNull();

    await()
        .atMost(AT_MOST_DURATION)
        .pollInterval(POLL_INTERVAL_DURATION)
        .untilAsserted(() -> {
          log.info("Waiting for event-service to receive the message and process ...");
          UserEventResponse[] userEventResponses = getUserEventResponses(userId);
          assertThat(userEventResponses.length).isEqualTo(3);
          assertThat(userEventResponses[2].type()).isEqualTo("DELETED");
        });
  }

  @Test
  @Order(7)
  void testDeleteUserWhenNonExistent() {
    URI userServiceUri = URI.create(String.format("%s/users/%s", USER_SERVICE_API_URL, 2L));
    MessageError messageError =
        restTestClient
            .delete()
            .uri(userServiceUri)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(MessageError.class)
            .returnResult()
            .getResponseBody();

    assertThat(messageError).isNotNull();
    assertThat(messageError.timestamp()).isNotEmpty();
    assertThat(messageError.status()).isEqualTo(404);
    assertThat(messageError.error()).isEqualTo("Not Found");
    assertThat(messageError.message()).isEqualTo("User with id '2' doesn't exist.");
    assertThat(messageError.path()).isEqualTo("/api/users/2");
    assertThat(messageError.errors()).isNull();
  }

  private UserEventResponse[] getUserEventResponses(Long userId) {
    URI eventServiceUri =
        URI.create(String.format("%s/events?userId=%s", EVENT_SERVICE_API_URL, userId));
    UserEventResponse[] userEventResponses =
        restTestClient
            .get()
            .uri(eventServiceUri)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(UserEventResponse[].class)
            .returnResult()
            .getResponseBody();

    assertThat(userEventResponses).isNotNull();
    return userEventResponses;
  }

  public static final Duration AT_MOST_DURATION = Duration.ofSeconds(10);
  public static final Duration POLL_INTERVAL_DURATION = Duration.ofSeconds(1);
}
