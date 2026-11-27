package com.flagforge.events;

import com.flagforge.common.ApiException;
import com.flagforge.flags.FeatureFlag;
import com.flagforge.flags.FeatureFlagRepository;
import com.flagforge.tenant.Environment;
import com.flagforge.tenant.EnvironmentRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ExperimentController {
    private final ExperimentRepository experiments;
    private final ConversionEventRepository conversions;
    private final FeatureFlagRepository flags;
    private final EnvironmentRepository environments;

    public ExperimentController(ExperimentRepository experiments, ConversionEventRepository conversions,
                                FeatureFlagRepository flags, EnvironmentRepository environments) {
        this.experiments=experiments; this.conversions=conversions; this.flags=flags; this.environments=environments;
    }

    public record CreateExperimentRequest(@NotBlank String hypothesis,@NotBlank String primaryMetric){}
    public record ConversionRequest(@NotNull UUID eventId,@NotBlank String subjectKey,@NotBlank String metricKey,@NotNull BigDecimal value,Instant timestamp){}
    public record ExperimentSummary(Experiment experiment,long conversionCount,BigDecimal conversionValue){}

    @PostMapping("/flags/{flagId}/experiments")
    public Experiment create(@PathVariable UUID flagId,@RequestBody @Valid CreateExperimentRequest request){
        FeatureFlag flag=flags.findById(flagId).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Flag not found"));
        return experiments.save(new Experiment(flag.getId(),request.hypothesis(),request.primaryMetric()));
    }

    @GetMapping("/flags/{flagId}/experiments")
    public List<ExperimentSummary> list(@PathVariable UUID flagId){
        return experiments.findByFlagId(flagId).stream().map(experiment->{
            List<ConversionEvent> rows=conversions.findByExperimentId(experiment.getId());
            BigDecimal total=rows.stream().map(ConversionEvent::getValue).reduce(BigDecimal.ZERO,BigDecimal::add);
            return new ExperimentSummary(experiment,rows.size(),total);
        }).toList();
    }

    @PostMapping("/experiments/{experimentId}/start")
    public Experiment start(@PathVariable UUID experimentId){
        Experiment experiment=experiments.findById(experimentId).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Experiment not found"));
        experiment.start();
        return experiments.save(experiment);
    }

    @PostMapping("/experiments/{experimentId}/stop")
    public Experiment stop(@PathVariable UUID experimentId){
        Experiment experiment=experiments.findById(experimentId).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Experiment not found"));
        experiment.stop();
        return experiments.save(experiment);
    }

    @PostMapping("/experiments/{experimentId}/conversions")
    public ConversionEvent conversion(@PathVariable UUID experimentId,@RequestBody @Valid ConversionRequest request){
        experiments.findById(experimentId).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Experiment not found"));
        if(conversions.existsByEventId(request.eventId())) throw new ApiException(HttpStatus.CONFLICT,"Duplicate conversion event");
        return conversions.save(new ConversionEvent(request.eventId(),experimentId,sha256(request.subjectKey()),
            request.metricKey(),request.value(),request.timestamp()==null?Instant.now():request.timestamp()));
    }

    private String sha256(String value){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}
    }
}
