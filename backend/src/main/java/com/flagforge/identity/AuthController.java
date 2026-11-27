package com.flagforge.identity;
import com.flagforge.common.ApiException;
import com.flagforge.security.JwtService;
import com.flagforge.tenant.Organization;
import com.flagforge.tenant.OrganizationRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final UserAccountRepository users;
    private final MembershipRepository memberships;
    private final OrganizationRepository organizations;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    public AuthController(UserAccountRepository users,MembershipRepository memberships,OrganizationRepository organizations,PasswordEncoder encoder,JwtService jwt){this.users=users;this.memberships=memberships;this.organizations=organizations;this.encoder=encoder;this.jwt=jwt;}
    public record RegisterRequest(@Email @NotBlank String email,@NotBlank String password,@NotBlank String organizationName){}
    public record LoginRequest(@Email @NotBlank String email,@NotBlank String password){}
    public record TokenResponse(String accessToken){}

    @PostMapping("/register")
    @Transactional
    public TokenResponse register(@RequestBody @Valid RegisterRequest request){
        if(users.existsByEmailIgnoreCase(request.email())) throw new ApiException(HttpStatus.CONFLICT,"Email already registered");
        UserAccount user=users.save(new UserAccount(request.email().trim().toLowerCase(),encoder.encode(request.password())));
        String slug=request.organizationName().trim().toLowerCase().replaceAll("[^a-z0-9]+","-").replaceAll("^-|-$","");
        if(slug.isBlank()) slug="organization-"+UUID.randomUUID();
        if(organizations.existsBySlug(slug)) throw new ApiException(HttpStatus.CONFLICT,"Organization slug already exists");
        Organization org=organizations.save(new Organization(request.organizationName().trim(),slug));
        memberships.save(new Membership(org.getId(),user.getId(),Role.OWNER));
        return new TokenResponse(jwt.create(user.getId(),user.getEmail()));
    }
    @PostMapping("/login")
    public TokenResponse login(@RequestBody @Valid LoginRequest request){
        UserAccount user=users.findByEmailIgnoreCase(request.email().trim().toLowerCase()).orElseThrow(()->new ApiException(HttpStatus.UNAUTHORIZED,"Invalid credentials"));
        if(!encoder.matches(request.password(),user.getPasswordHash())) throw new ApiException(HttpStatus.UNAUTHORIZED,"Invalid credentials");
        return new TokenResponse(jwt.create(user.getId(),user.getEmail()));
    }
}
