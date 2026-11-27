package com.flagforge.flags;
import com.flagforge.audit.AuditLog;
import com.flagforge.audit.AuditLogRepository;
import com.flagforge.common.ApiException;
import com.flagforge.config.ConfigCacheInvalidator;
import com.flagforge.evaluation.EvaluationEngine;
import com.flagforge.identity.*;
import com.flagforge.tenant.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class FlagController {
    private final FeatureFlagRepository flags;
    private final TargetingRuleRepository rules;
    private final EnvironmentRepository environments;
    private final ProjectRepository projects;
    private final MembershipRepository memberships;
    private final UserAccountRepository users;
    private final AuditLogRepository audits;
    private final EvaluationEngine engine;
    private final ConfigCacheInvalidator configCache;
    public FlagController(FeatureFlagRepository flags,TargetingRuleRepository rules,EnvironmentRepository environments,ProjectRepository projects,MembershipRepository memberships,UserAccountRepository users,AuditLogRepository audits,EvaluationEngine engine,ConfigCacheInvalidator configCache){this.flags=flags;this.rules=rules;this.environments=environments;this.projects=projects;this.memberships=memberships;this.users=users;this.audits=audits;this.engine=engine;this.configCache=configCache;}

    public record CreateFlagRequest(@NotBlank String key,@NotBlank String name,String description){}
    public record UpdateFlagRequest(Long expectedVersion,String name,String description,Boolean enabled,Boolean archived,String defaultVariation,Integer percentage,String rolloutSalt){}
    public record RuleRequest(@NotBlank String attribute,@NotBlank String operator,String value,@NotBlank String serveVariation){}
    public record EvaluationRequest(UUID environmentId,@NotBlank String flagKey,@NotBlank String userKey,Map<String,String> attributes){}

    @PostMapping("/environments/{envId}/flags")
    @Transactional
    public FeatureFlag create(@PathVariable UUID envId,@RequestBody @Valid CreateFlagRequest request,Authentication authentication){
        Environment env=environment(envId);
        requireWrite(orgId(projects,env.getProjectId()),authentication);
        if(flags.findByEnvironmentIdAndKey(envId,request.key()).isPresent()) throw new ApiException(HttpStatus.CONFLICT,"Flag key already exists");
        FeatureFlag flag=flags.save(new FeatureFlag(envId,request.key().trim(),request.name().trim(),request.description()));
        recordAudit(orgId(projects,env.getProjectId()),authentication,"CREATE","FEATURE_FLAG",flag.getId(),null,"key="+flag.getKey());
        env.bumpConfigVersion(); environments.save(env);configCache.invalidate(env);
        return flag;
    }
    @GetMapping("/environments/{envId}/flags")
    public List<FeatureFlag> list(@PathVariable UUID envId,Authentication authentication){
        Environment env=environment(envId);requireRead(orgId(projects,env.getProjectId()),authentication);
        return flags.findAll().stream().filter(f->f.getEnvironmentId().equals(envId)).toList();
    }
    @PatchMapping("/flags/{flagId}")
    @Transactional
    public FeatureFlag update(@PathVariable UUID flagId,@RequestBody @Valid UpdateFlagRequest request,Authentication authentication){
        FeatureFlag flag=flags.findById(flagId).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Flag not found"));
        Environment env=environment(flag.getEnvironmentId());
        requireWrite(orgId(projects,env.getProjectId()),authentication);
        if(request.expectedVersion()!=null&&request.expectedVersion()!=flag.getVersion()) throw new ApiException(HttpStatus.CONFLICT,"Expected flag version "+request.expectedVersion()+" but current version is "+flag.getVersion());
        if(request.percentage()!=null&&(request.percentage()<0||request.percentage()>100)) throw new ApiException(HttpStatus.BAD_REQUEST,"Percentage must be between 0 and 100");
        String before="enabled="+flag.isEnabled()+",version="+flag.getVersion();
        flag.update(request.name(),request.description(),request.enabled(),request.archived(),request.defaultVariation(),request.percentage(),request.rolloutSalt());
        try{flag=flags.saveAndFlush(flag);}catch(ObjectOptimisticLockingFailureException ex){throw new ApiException(HttpStatus.CONFLICT,"Flag changed concurrently");}
        recordAudit(orgId(projects,env.getProjectId()),authentication,"UPDATE","FEATURE_FLAG",flag.getId(),before,"version="+flag.getVersion());
        env.bumpConfigVersion();environments.save(env);configCache.invalidate(env);
        return flag;
    }
    @PutMapping("/flags/{flagId}/rules")
    @Transactional
    public List<TargetingRule> replaceRules(@PathVariable UUID flagId,@RequestBody List<@Valid RuleRequest> request,Authentication authentication){
        FeatureFlag flag=flags.findById(flagId).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Flag not found"));
        Environment env=environment(flag.getEnvironmentId());UUID orgId=orgId(projects,env.getProjectId());requireWrite(orgId,authentication);
        if(request.size()>100) throw new ApiException(HttpStatus.BAD_REQUEST,"Maximum 100 targeting rules");
        for(RuleRequest r:request){
            if(!List.of("user.key","key","country","plan").contains(r.attribute())) throw new ApiException(HttpStatus.BAD_REQUEST,"Unsupported attribute");
            if(!List.of("EQUALS","NOT_EQUALS","IN_LIST","EXISTS").contains(r.operator().toUpperCase())) throw new ApiException(HttpStatus.BAD_REQUEST,"Unsupported operator");
        }
        rules.deleteAll(rules.findByFlagIdOrderByPriorityAsc(flagId));
        List<TargetingRule> saved=new java.util.ArrayList<>();
        for(int i=0;i<request.size();i++){RuleRequest r=request.get(i);saved.add(rules.save(new TargetingRule(flagId,i+1,r.attribute(),r.operator().toUpperCase(),r.value(),r.serveVariation())));}
        recordAudit(orgId,authentication,"REPLACE_RULES","FEATURE_FLAG",flagId,null,"count="+saved.size());
        env.bumpConfigVersion();environments.save(env);configCache.invalidate(env);
        return saved;
    }
    @PostMapping("/evaluate")
    public EvaluationEngine.EvaluationResult evaluate(@RequestBody @Valid EvaluationRequest request,Authentication authentication){
        if(authentication==null) throw new ApiException(HttpStatus.UNAUTHORIZED,"Unauthenticated");
        if(request.environmentId()==null) throw new ApiException(HttpStatus.BAD_REQUEST,"environmentId is required");
        FeatureFlag flag=flags.findByEnvironmentIdAndKey(request.environmentId(),request.flagKey()).orElse(null);
        if(flag==null)return new EvaluationEngine.EvaluationResult(false,"off","FLAG_NOT_FOUND",0,null);
        Environment env=environment(request.environmentId());
        requireRead(orgId(projects,env.getProjectId()),authentication);
        return engine.evaluate(flag,rules.findByFlagIdOrderByPriorityAsc(flag.getId()),new EvaluationEngine.UserContext(request.userKey(),request.attributes()),null);
    }

    private Environment environment(UUID id){return environments.findById(id).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Environment not found"));}
    private UUID orgId(ProjectRepository projectRepo,UUID projectId){Project p=projectRepo.findById(projectId).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Project not found"));return p.getOrganizationId();}
    private UserAccount currentUser(Authentication authentication){if(authentication==null)return null;return users.findByEmailIgnoreCase(authentication.getName()).orElseThrow(()->new ApiException(HttpStatus.UNAUTHORIZED,"Unauthenticated"));}
    private void requireRead(UUID orgId,Authentication authentication){requireRole(orgId,authentication,Role.OWNER,Role.ADMIN,Role.DEVELOPER,Role.READ_ONLY);}
    private void requireWrite(UUID orgId,Authentication authentication){requireRole(orgId,authentication,Role.OWNER,Role.ADMIN,Role.DEVELOPER);}
    private void requireRole(UUID orgId,Authentication authentication,Role... allowed){UserAccount user=currentUser(authentication);Membership m=memberships.findByOrganizationIdAndUserId(orgId,user.getId()).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Organization not found"));for(Role r:allowed)if(m.getRole()==r)return;throw new ApiException(HttpStatus.FORBIDDEN,"Insufficient role");}
    private void recordAudit(UUID orgId,Authentication authentication,String action,String type,UUID id,String before,String after){UserAccount user=currentUser(authentication);audits.save(new AuditLog(orgId,user.getId(),action,type,id,before,after));}
}
