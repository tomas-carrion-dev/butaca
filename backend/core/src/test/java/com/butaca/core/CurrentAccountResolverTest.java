package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.butaca.shared.BuyerId;
import com.butaca.shared.OrganizerId;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class CurrentAccountResolverTest {

    /** The account of the buyer in the local realm. */
    private static final String ACCOUNT = "5b0f6f0e-6d0b-4c53-9d53-0f6a5c1f7a01";

    private final MockMvc api = MockMvcBuilders.standaloneSetup(new EchoController())
            .setCustomArgumentResolvers(new CurrentAccountResolver())
            .build();

    @Test
    void givesTheAuthenticatedAccount() throws Exception {
        assertThat(contentAs(ACCOUNT, "/buyer")).isEqualTo("buyer " + ACCOUNT);
        assertThat(contentAs(ACCOUNT, "/organizer")).isEqualTo("organizer " + ACCOUNT);
    }

    @Test
    void rejectsARequestWithoutAccount() throws Exception {
        assertThat(api.perform(get("/buyer")).andReturn().getResponse().getStatus())
                .isEqualTo(401);
        assertThat(api.perform(get("/organizer")).andReturn().getResponse().getStatus())
                .isEqualTo(401);
    }

    private String contentAs(String account, String path) throws Exception {
        return api.perform(get(path).principal(() -> account))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    /** The application does not find it, because it is inside a test. */
    @RestController
    static class EchoController {

        @GetMapping("/buyer")
        String buyer(BuyerId buyer) {
            return "buyer " + buyer.value();
        }

        @GetMapping("/organizer")
        String organizer(OrganizerId organizer) {
            return "organizer " + organizer.value();
        }
    }
}
