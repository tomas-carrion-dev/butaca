package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.PathParameter;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.web.method.HandlerMethod;

class OpenApiConfigurationTest {

    @Test
    void describesTheAnswerToAMissingHeader() throws Exception {
        assertThat(responsesWith(new HeaderParameter().required(true))).containsExactly("422");
        assertThat(responsesWith(new HeaderParameter().required(false))).isEmpty();
    }

    /** A wrong identifier in the path is 400, which every operation already describes. */
    @Test
    void addsNothingForAPathParameter() throws Exception {
        assertThat(responsesWith(new PathParameter().required(true))).isEmpty();
    }

    private static Set<String> responsesWith(Parameter parameter) throws NoSuchMethodException {
        var operation = new Operation().addParametersItem(parameter).responses(new ApiResponses());
        var methodWithoutValidation = new HandlerMethod(new Object(), "toString");
        return new OpenApiConfiguration()
                .validationProblems()
                .customize(operation, methodWithoutValidation)
                .getResponses()
                .keySet();
    }
}
