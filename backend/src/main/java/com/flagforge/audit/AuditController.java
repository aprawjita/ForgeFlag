package com.flagforge.audit;
import com.flagforge.common.ApiException;
import com.flagforge.identity.Membership;
import com.flagforge.identity.MembershipRepository;
import com.flagforge.identity.Role;
import com.flagforge.identity.UserAccount;
import com.flagforge.identity.UserAccountRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-logs")
public class AuditController {
    private final AuditLogRepository audits;
    private final MembershipRepository memberships;
    private final UserAccountRepository users;
    public AuditController(AuditLogRepository audits,MembershipRepository memberships,UserAccountRepository users){this.audits=audits;this.memberships=memberships;this.users=users;}
    @GetMapping
    public List<AuditLog> search(@RequestParam UUID organizationId,Authentication authentication){
        if(authentication==null) throw new ApiException(HttpStatus.UNAUTHORIZED,"Unauthenticated");
        UserAccount user=users.findByEmailIgnoreCase(authentication.getName()).orElseThrow(()->new ApiException(HttpStatus.UNAUTHORIZED,"Unauthenticated"));
        Membership membership=memberships.findByOrganizationIdAndUserId(organizationId,user.getId()).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Organization not found"));
        if(membership.getRole()==null)throw new ApiException(HttpStatus.FORBIDDEN,"Insufficient role");
        return audits.findByOrganizationIdOrderByCreatedAtDesc(organizationId);
    }
}
