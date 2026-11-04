package com.hallo.api.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.hallo.api.auth.dto.request.RegisterRequest;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

class RegisterRequestValidationTest {

  private Validator validator;

  @BeforeEach
  void setUp() {
    validator = Validation.buildDefaultValidatorFactory().getValidator();
  }

  private Set<String> invalidFields(RegisterRequest request) {
    return validator.validate(request).stream()
        .map(violation -> violation.getPropertyPath().toString())
        .collect(Collectors.toSet());
  }

  private RegisterRequest validRequest() {
    RegisterRequest request = new RegisterRequest();
    request.setAccount("newuser");
    request.setNickname("新用户");
    request.setPassword("123456");
    request.setMail("new@example.com");
    request.setSpaceInviteCode("ABC123");
    return request;
  }

  @Test
  void blankFields_areRejected() {
    Set<String> fields = invalidFields(new RegisterRequest());

    assertEquals(Set.of("account", "nickname", "password", "mail", "spaceInviteCode"), fields);
  }

  @Test
  void validRequest_passesValidation() {
    assertTrue(invalidFields(validRequest()).isEmpty());
  }

  @Test
  void invalidMail_isRejected() {
    RegisterRequest request = validRequest();
    request.setMail("not-an-email");

    assertEquals(Set.of("mail"), invalidFields(request));
  }

  @Test
  void overlongFieldsAndWrongInviteLength_areRejected() {
    RegisterRequest request = validRequest();
    request.setAccount("a".repeat(51));
    request.setNickname("昵".repeat(51));
    request.setSpaceInviteCode("A".repeat(7));

    assertEquals(Set.of("account", "nickname", "spaceInviteCode"), invalidFields(request));
  }

  @Test
  void fiveCharacterInviteCode_isRejected() {
    RegisterRequest request = validRequest();
    request.setSpaceInviteCode("ABC12");

    assertEquals(Set.of("spaceInviteCode"), invalidFields(request));
  }
}
