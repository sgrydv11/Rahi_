package com.hoopr.config;
import com.fasterxml.jackson.core.StreamReadConstraints;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.*;
@Configuration
public class JsonSafetyConfig {
 @Bean Jackson2ObjectMapperBuilderCustomizer boundedJson(){return builder->builder.postConfigurer(mapper->mapper.getFactory().setStreamReadConstraints(
  StreamReadConstraints.builder().maxNestingDepth(50).maxStringLength(3000000).maxNumberLength(128).build()));}
}
