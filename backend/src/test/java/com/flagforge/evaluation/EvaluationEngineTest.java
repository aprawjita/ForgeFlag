package com.flagforge.evaluation;

import com.flagforge.flags.FeatureFlag;
import com.flagforge.flags.TargetingRule;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EvaluationEngineTest {
    private final EvaluationEngine engine=new EvaluationEngine();

    @Test
    void targetRuleWinsBeforeRollout(){
        UUID environmentId=UUID.randomUUID();
        FeatureFlag flag=new FeatureFlag(environmentId,"checkout","Checkout","Fast checkout");
        TargetingRule rule=new TargetingRule(flag.getId(),1,"country","EQUALS","IN","on");
        EvaluationEngine.EvaluationResult result=engine.evaluate(flag,List.of(rule),
            new EvaluationEngine.UserContext("user-1",Map.of("country","IN")),null);
        assertTrue(result.enabled());
        assertEquals("RULE_MATCH",result.reason());
    }

    @Test
    void rolloutBucketIsStableAndWithinRange(){
        UUID environmentId=UUID.randomUUID();
        int first=engine.bucket(environmentId.toString(),"checkout","salt","user-1");
        int second=engine.bucket(environmentId.toString(),"checkout","salt","user-1");
        assertEquals(first,second);
        assertTrue(first>=0&&first<10000);
    }

    @Test
    void disabledFlagUsesExplicitReason(){
        FeatureFlag flag=new FeatureFlag(UUID.randomUUID(),"checkout","Checkout","Fast checkout");
        flag.update(null,null,false,null,null,null,null);
        EvaluationEngine.EvaluationResult result=engine.evaluate(flag,List.of(),
            new EvaluationEngine.UserContext("user-1",Map.of()),null);
        assertFalse(result.enabled());
        assertEquals("FLAG_DISABLED",result.reason());
    }

    @Test
    void percentageRolloutKeepsUsersOutsideTheBucketDisabled(){
        UUID environmentId=UUID.randomUUID();
        FeatureFlag flag=new FeatureFlag(environmentId,"checkout","Checkout","Fast checkout");
        flag.update(null,null,null,null,"on",1,null);
        String excludedUser="user-1";
        while(engine.bucket(environmentId.toString(),flag.getKey(),flag.getRolloutSalt(),excludedUser)<100){
            excludedUser+="-next";
        }
        EvaluationEngine.EvaluationResult result=engine.evaluate(flag,List.of(),
            new EvaluationEngine.UserContext(excludedUser,Map.of()),null);
        assertFalse(result.enabled());
        assertEquals("off",result.value());
        assertEquals("PERCENTAGE_NOT_SELECTED",result.reason());
    }
}
