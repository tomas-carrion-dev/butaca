package com.butaca.core;

import com.butaca.shared.BuyerId;
import com.butaca.shared.OrganizerId;
import com.butaca.web.ValidationProblem;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.servers.Server;
import jakarta.validation.Constraint;
import jakarta.validation.Valid;
import java.util.Arrays;
import java.util.Currency;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springdoc.core.customizers.GlobalOperationCustomizer;
import org.springdoc.core.customizers.ParameterCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;

/** What springdoc cannot deduce from the code. */
@TestConfiguration(proxyBeanMethods = false)
class OpenApiConfiguration {

    private static final String VALIDATION_PROBLEM =
            Components.COMPONENTS_SCHEMAS_REF + ValidationProblem.class.getSimpleName();

    static {
        SpringDocUtils.getConfig()
                // They come from the authenticated request, so a client never sends them
                .addRequestWrapperToIgnore(BuyerId.class, OrganizerId.class)
                // Jackson writes only the code
                .replaceWithClass(Currency.class, String.class);
    }

    @Bean
    OpenAPI description() {
        return new OpenAPI().info(new Info().title("Butaca API").version("v1")).servers(List.of(new Server().url("/")));
    }

    @Bean
    RecordSchemas recordSchemas() {
        return new RecordSchemas();
    }

    /** A parameter can be missing, but there is no way to send a null in a URL. */
    @Bean
    ParameterCustomizer parametersAreNeverNull() {
        return (parameter, method) -> {
            if (parameter != null && parameter.getSchema() != null) {
                parameter.getSchema().getTypes().remove("null");
            }
            return parameter;
        };
    }

    /**
     * The error handler answers for every operation, so no controller declares this problem. It joins
     * the ones that a controller declares with the same status.
     */
    @Bean
    GlobalOperationCustomizer validationProblems() {
        return (operation, method) -> {
            if (hasRequiredHeader(operation)
                    || Arrays.stream(method.getMethodParameters()).anyMatch(OpenApiConfiguration::isValidated)) {
                ApiResponse response = operation
                        .getResponses()
                        .computeIfAbsent(
                                "422",
                                status -> new ApiResponse()
                                        .description("Some values are not valid")
                                        .content(new Content()
                                                .addMediaType(
                                                        MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                                        new io.swagger.v3.oas.models.media.MediaType())));
                var body = response.getContent().get(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                body.setSchema(withValidationProblem(body.getSchema()));
            }
            return operation;
        };
    }

    @Bean
    GlobalOpenApiCustomizer problemSchemas() {
        return api -> {
            ModelConverters.getInstance(true).readAll(ValidationProblem.class).forEach(api.getComponents()::addSchemas);
            Schema<?> generic = api.getComponents().getSchemas().get(ProblemDetail.class.getSimpleName());
            generic.setRequired(List.of("status", "title"));
            // Spring writes its content next to the other fields, and we never use it
            generic.getProperties().remove("properties");
        };
    }

    private static Schema<?> withValidationProblem(@Nullable Schema<?> declared) {
        Schema<?> problem = new Schema<>().$ref(VALIDATION_PROBLEM);
        if (declared == null) {
            return problem;
        }
        Schema<?> all = declared.getOneOf() == null ? new Schema<>().addOneOfItem(declared) : declared;
        return all.addOneOfItem(problem);
    }

    /** The error handler lists a missing header like any other invalid value. */
    private static boolean hasRequiredHeader(Operation operation) {
        return operation.getParameters() != null
                && operation.getParameters().stream()
                        .anyMatch(parameter ->
                                "header".equals(parameter.getIn()) && Boolean.TRUE.equals(parameter.getRequired()));
    }

    private static boolean isValidated(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(Valid.class)
                || Arrays.stream(parameter.getParameterAnnotations())
                        .anyMatch(annotation -> annotation.annotationType().isAnnotationPresent(Constraint.class));
    }
}
