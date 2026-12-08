package in.abnv.gatekeeper.management.service;

import in.abnv.gatekeeper.management.dto.requestDto.LoginRequest;
import in.abnv.gatekeeper.management.dto.responseDto.LoginResponse;
import in.abnv.gatekeeper.management.entity.ManagementUser;
import in.abnv.gatekeeper.management.entity.OrganizationStatus;
import in.abnv.gatekeeper.management.exception.ApiException;
import in.abnv.gatekeeper.management.repository.ManagementUserRepository;
import jakarta.persistence.Table;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;


@Service
public class AuthenticationService {
    private final ManagementUserRepository managementUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final long expirationSeconds;


    public AuthenticationService(ManagementUserRepository managementUserRepository,
                                 PasswordEncoder passwordEncoder,
                                 JwtEncoder jwtEncoder,
                                 @Value("${security.jwt.expiration-seconds}") long  expirationSeconds) {
        this.managementUserRepository = managementUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.exprirationSeconds = expirationSeconds;
    }

    @Transactional(readOnly = true)
    public LoginRequest login(LoginRequest loginRequest) {
        ManagementUser user = managementUserRepository.findByUsername(loginRequest.getUsername())
                .orElseThrow(() -> invalidCredentials());
        if(!user.isEnabled() || !passwordEncoder.matches(loginRequest.getPassword(), user.getPasswordHash())) {
            throw invalidCredentials();r
        }
        if(user.getOrganization() != null && user.getOrganization().getStatus() != OrganizationStatus.ACTIVE){
            throw new ApiException( HttpStatus.FORBIDDEN, "Invalid Username or Password");
        }

        Instant issuedAt = Instant.now();
        String role = user.getRole().getName();
        Long OrganizationId = user.getOrganization() ==  null ? null : user.getOrganization().getId();


        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("gatekeeeper_api_management")
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(expirationSeconds))
                .subject(user.getUsername())
                .claim("role", role);

        if(OrganizationId != null){
            claims.claim("organizationId", OrganizationId);
        }

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims.build())).getTokenValue();

        return new LoginResponse(token, "Bearer", expirationSeconds, role, OrganizationId);



    }

    private RuntimeException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "Invalid Username or Password")
    }
}
