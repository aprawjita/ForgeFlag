package com.flagforge.evaluation;
import com.flagforge.flags.FeatureFlag;
import com.flagforge.flags.TargetingRule;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class EvaluationEngine {
    public record EvaluationResult(boolean enabled,String value,String reason,long flagVersion,UUIDRef ruleId){}
    public record UUIDRef(String value){}
    public record UserContext(String key,Map<String,String> attributes){}

    public EvaluationResult evaluate(FeatureFlag flag,List<TargetingRule> rules,UserContext user,UUIDRef ignored){
        if(flag.isArchived()) return new EvaluationResult(false,"off","FLAG_DISABLED",flag.getVersion(),null);
        if(!flag.isEnabled()) return new EvaluationResult(false,"off","FLAG_DISABLED",flag.getVersion(),null);
        for(TargetingRule rule:rules){
            if(matches(rule,user)){
                boolean enabled=!rule.getServeVariation().equalsIgnoreCase("off");
                return new EvaluationResult(enabled,rule.getServeVariation(),"RULE_MATCH",flag.getVersion(),new UUIDRef(rule.getId().toString()));
            }
        }
        if(flag.getPercentage()>0){
            int bucket=bucket(flag.getEnvironmentId().toString(),flag.getKey(),flag.getRolloutSalt(),user.key());
            if(bucket < flag.getPercentage()*100){
                boolean enabled=!flag.getDefaultVariation().equalsIgnoreCase("off");
                return new EvaluationResult(enabled,flag.getDefaultVariation(),"PERCENTAGE_ROLLOUT",flag.getVersion(),null);
            }
            return new EvaluationResult(false,"off","PERCENTAGE_NOT_SELECTED",flag.getVersion(),null);
        }
        boolean enabled=!flag.getDefaultVariation().equalsIgnoreCase("off");
        return new EvaluationResult(enabled,flag.getDefaultVariation(),"DEFAULT",flag.getVersion(),null);
    }
    public boolean matches(TargetingRule rule,UserContext user){
        String actual=user.attributes()==null?null:user.attributes().get(rule.getAttribute());
        if(actual==null&&(rule.getAttribute().equals("key")||rule.getAttribute().equals("user.key"))) actual=user.key();
        return switch(rule.getOperator().toUpperCase()){
            case "EQUALS" -> actual!=null&&actual.equals(rule.getValue());
            case "NOT_EQUALS" -> actual!=null&&!actual.equals(rule.getValue());
            case "IN_LIST" -> actual!=null&&java.util.Arrays.stream(rule.getValue()==null?new String[0]:rule.getValue().split(",")).map(String::trim).anyMatch(actual::equals);
            case "EXISTS" -> actual!=null&&!actual.isBlank();
            default -> false;
        };
    }
    public int bucket(String environmentId,String flagKey,String salt,String userKey){
        if(userKey==null||userKey.isBlank()) userKey="anonymous";
        String tuple=environmentId+"."+flagKey+"."+salt+"."+userKey;
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(tuple.getBytes(StandardCharsets.UTF_8));
            long value=((long)(digest[0]&0xff)<<24)|((long)(digest[1]&0xff)<<16)|((long)(digest[2]&0xff)<<8)|(digest[3]&0xff);
            return (int)((value&0xFFFFFFFFL)%10000);
        }catch(Exception e){throw new IllegalStateException(e);}
    }
}
