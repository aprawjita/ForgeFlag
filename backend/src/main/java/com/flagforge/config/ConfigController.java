package com.flagforge.config;
import com.flagforge.common.ApiException;
import com.flagforge.flags.FeatureFlag;
import com.flagforge.flags.FeatureFlagRepository;
import com.flagforge.flags.TargetingRule;
import com.flagforge.flags.TargetingRuleRepository;
import com.flagforge.tenant.Environment;
import com.flagforge.tenant.EnvironmentRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.time.Duration;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import org.springframework.scheduling.annotation.Scheduled;

@RestController
@RequestMapping("/api/v1/sdk")
public class ConfigController {
    private final EnvironmentRepository environments;
    private final FeatureFlagRepository flags;
    private final TargetingRuleRepository rules;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final MeterRegistry metrics;
    private final Map<UUID, Set<SseEmitter>> streams = new ConcurrentHashMap<>();
    private final Map<UUID, Long> streamedVersions = new ConcurrentHashMap<>();
    public ConfigController(EnvironmentRepository environments,FeatureFlagRepository flags,TargetingRuleRepository rules,StringRedisTemplate redis,ObjectMapper objectMapper,MeterRegistry metrics){this.environments=environments;this.flags=flags;this.rules=rules;this.redis=redis;this.objectMapper=objectMapper;this.metrics=metrics;}
    public record RuleSnapshot(String id,int priority,String attribute,String operator,String value,String serveVariation){}
    public record FlagSnapshot(String key,String name,boolean enabled,boolean archived,String defaultVariation,int percentage,String rolloutSalt,long version,List<RuleSnapshot> rules){}
    public record ConfigSnapshot(java.util.UUID environmentId,long version,List<FlagSnapshot> flags){}

    @GetMapping("/config")
    public ConfigSnapshot config(@RequestHeader("X-SDK-Key") String sdkKey){
        String hash=sha256(sdkKey);
        String cacheKey="flagforge:config:"+sha256(hash);
        try {
            String cached=redis.opsForValue().get(cacheKey);
            if(cached!=null){
                ConfigSnapshot snapshot=objectMapper.readValue(cached,ConfigSnapshot.class);
                metrics.counter("flagforge.config.cache","result","hit").increment();
                return snapshot;
            }
            metrics.counter("flagforge.config.cache","result","miss").increment();
        } catch(Exception ignored) {
            metrics.counter("flagforge.config.cache","result","fallback").increment();
        }
        Environment env=environments.findBySdkKeyHash(hash).orElseThrow(()->new ApiException(HttpStatus.UNAUTHORIZED,"Invalid SDK key"));
        List<FlagSnapshot> snapshots=flags.findAll().stream().filter(f->f.getEnvironmentId().equals(env.getId())).map(f->{
            List<RuleSnapshot> rs=rules.findByFlagIdOrderByPriorityAsc(f.getId()).stream().map(r->new RuleSnapshot(r.getId().toString(),r.getPriority(),r.getAttribute(),r.getOperator(),r.getValue(),r.getServeVariation())).toList();
            return new FlagSnapshot(f.getKey(),f.getName(),f.isEnabled(),f.isArchived(),f.getDefaultVariation(),f.getPercentage(),f.getRolloutSalt(),f.getVersion(),rs);
        }).toList();
        ConfigSnapshot snapshot=new ConfigSnapshot(env.getId(),env.getConfigVersion(),snapshots);
        try {
            redis.opsForValue().set(cacheKey,objectMapper.writeValueAsString(snapshot),Duration.ofSeconds(30));
        } catch(Exception ignored) {
            metrics.counter("flagforge.config.cache","result","fallback").increment();
        }
        return snapshot;
    }
    @GetMapping(value="/config/stream", produces="text/event-stream")
    public SseEmitter stream(@RequestHeader("X-SDK-Key") String sdkKey){
        String hash=sha256(sdkKey);
        Environment env=environments.findBySdkKeyHash(hash)
            .orElseThrow(()->new ApiException(HttpStatus.UNAUTHORIZED,"Invalid SDK key"));
        SseEmitter emitter=new SseEmitter(300_000L);
        streams.computeIfAbsent(env.getId(),id->new CopyOnWriteArraySet()).add(emitter);
        streamedVersions.putIfAbsent(env.getId(),env.getConfigVersion());
        emitter.onCompletion(()->removeStream(env.getId(),emitter));
        emitter.onTimeout(()->removeStream(env.getId(),emitter));
        try{
            emitter.send(SseEmitter.event().name("config-version").data(env.getConfigVersion()));
        }catch(Exception ignored){}
        return emitter;
    }
    @Scheduled(fixedDelay=2000)
    void notifyVersionChanges(){
        for(UUID environmentId:streams.keySet()){
            environments.findById(environmentId).ifPresent(environment->{
                long sent=streamedVersions.getOrDefault(environmentId,environment.getConfigVersion());
                if(sent==environment.getConfigVersion())return;
                streamedVersions.put(environmentId,environment.getConfigVersion());
                for(SseEmitter emitter:streams.getOrDefault(environmentId,Set.of())){
                    try{emitter.send(SseEmitter.event().name("config-version").data(environment.getConfigVersion()));}
                    catch(Exception e){removeStream(environmentId,emitter);}
                }
            });
        }
    }
    private void removeStream(UUID environmentId,SseEmitter emitter){
        Set<SseEmitter> set=streams.get(environmentId);
        if(set!=null){
            set.remove(emitter);
            if(set.isEmpty())streams.remove(environmentId,set);
        }
    }
    private String sha256(String value){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}
    }
}
