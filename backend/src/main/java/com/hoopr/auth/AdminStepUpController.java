package com.hoopr.auth;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/admin-auth")
public class AdminStepUpController {
 private final AdminStepUp stepUp;
 public AdminStepUpController(AdminStepUp stepUp){this.stepUp=stepUp;}
 @GetMapping("/status") public AdminStepUp.Status status(@AuthenticationPrincipal Jwt jwt){return stepUp.status(jwt);}
 @PostMapping("/request") public AdminStepUp.Challenge request(@AuthenticationPrincipal Jwt jwt){return stepUp.request(jwt);}
 public record Verify(@NotNull UUID challengeId,@NotBlank @Pattern(regexp="[0-9]{6}") String code){}
 @PostMapping("/verify") public AdminStepUp.Status verify(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Verify body){return stepUp.verify(jwt,body.challengeId(),body.code());}
}
