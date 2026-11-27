package com.flagforge.tenant;
import com.flagforge.common.ApiException;
import com.flagforge.identity.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class TenantController {
    private final UserAccountRepository users;
    private final MembershipRepository memberships;
    private final OrganizationRepository organizations;
    private final ProjectRepository projects;
    private final EnvironmentRepository environments;
    public TenantController(UserAccountRepository users,MembershipRepository memberships,OrganizationRepository organizations,ProjectRepository projects,EnvironmentRepository environments){this.users=users;this.memberships=memberships;this.organizations=organizations;this.projects=projects;this.environments=environments;}
    public record OrganizationRequest(@NotBlank String name){}
    public record MemberRequest(@NotBlank String email,Role role){}
    public record ProjectRequest(UUID organizationId,@NotBlank String name,@NotBlank String key){}
    public record EnvironmentRequest(UUID projectId,@NotBlank String name,@NotBlank String key){}
    public record EnvironmentResponse(Environment environment,String sdkKey){}

    @GetMapping("/organizations")
    public List<Organization> organizations(Authentication authentication){
        UserAccount user=currentUser(authentication);
        return memberships.findAll().stream().filter(m->m.getUserId().equals(user.getId())).map(m->organizations.findById(m.getOrganizationId()).orElse(null)).filter(java.util.Objects::nonNull).toList();
    }
    @PostMapping("/organizations")
    @Transactional
    public Organization createOrganization(@RequestBody @Valid OrganizationRequest request,Authentication authentication){
        UserAccount user=currentUser(authentication);
        String slug=request.name().trim().toLowerCase().replaceAll("[^a-z0-9]+","-").replaceAll("^-|-$","");
        if(organizations.existsBySlug(slug)) throw new ApiException(HttpStatus.CONFLICT,"Organization slug already exists");
        Organization org=organizations.save(new Organization(request.name().trim(),slug));
        memberships.save(new Membership(org.getId(),user.getId(),Role.OWNER));
        return org;
    }
    @PostMapping("/organizations/{orgId}/members")
    @Transactional
    public Membership addMember(@PathVariable UUID orgId,@RequestBody @Valid MemberRequest request,Authentication authentication){
        requireRole(orgId,authentication,Role.OWNER,Role.ADMIN);
        UserAccount member=users.findByEmailIgnoreCase(request.email().trim().toLowerCase()).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"User not found"));
        if(memberships.findByOrganizationIdAndUserId(orgId,member.getId()).isPresent()) throw new ApiException(HttpStatus.CONFLICT,"User is already a member");
        return memberships.save(new Membership(orgId,member.getId(),request.role()));
    }
    @PostMapping("/projects")
    @Transactional
    public Project createProject(@RequestBody @Valid ProjectRequest request,Authentication authentication){
        requireRole(request.organizationId(),authentication,Role.OWNER,Role.ADMIN,Role.DEVELOPER);
        organizations.findById(request.organizationId()).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Organization not found"));
        return projects.save(new Project(request.organizationId(),request.name().trim(),request.key().trim()));
    }
    @PostMapping("/projects/{projectId}/environments")
    @Transactional
    public EnvironmentResponse createEnvironment(@PathVariable UUID projectId,@RequestBody @Valid EnvironmentRequest request,Authentication authentication){
        Project project=projects.findById(projectId).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Project not found"));
        requireRole(project.getOrganizationId(),authentication,Role.OWNER,Role.ADMIN,Role.DEVELOPER);
        String raw=UUID.randomUUID().toString()+"."+UUID.randomUUID();
        String hash=sha256(raw);
        Environment environment=environments.save(new Environment(projectId,request.name().trim(),request.key().trim(),hash));
        return new EnvironmentResponse(environment,raw);
    }

    private UserAccount currentUser(Authentication authentication){
        if(authentication==null||authentication.getName()==null) throw new ApiException(HttpStatus.UNAUTHORIZED,"Unauthenticated");
        return users.findByEmailIgnoreCase(authentication.getName()).orElseThrow(()->new ApiException(HttpStatus.UNAUTHORIZED,"Unauthenticated"));
    }
    private void requireRole(UUID orgId,Authentication authentication,Role... allowed){
        UserAccount user=currentUser(authentication);
        Membership membership=memberships.findByOrganizationIdAndUserId(orgId,user.getId()).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Organization not found"));
        for(Role role:allowed) if(membership.getRole()==role)return;
        throw new ApiException(HttpStatus.FORBIDDEN,"Insufficient role");
    }
    private String sha256(String value){
        try{byte[] digest=MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));return HexFormat.of().formatHex(digest);}
        catch(Exception e){throw new IllegalStateException(e);}
    }
}
