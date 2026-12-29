package com.github.elevator.infrastructure.adapter.web;

import com.github.elevator.core.model.Floor;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.infrastructure.AbstractPostgresIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The two interactions from the request to the event, against a real PostgreSQL. Each test
 * runs in a transaction which is rolled back: MockMvc handles a request on the thread of
 * the test, so the transaction of an interaction joins the one of the test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ElevatorControllerIT extends AbstractPostgresIT {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    PersistenceGatewayOutputPort gateway;

    @Autowired
    OpenEmitter openEmitter;

    /*
        Pins what the design relies on: the snapshot is presented before the controller has
        returned the emitter, and still reaches the page.
     */
    @Test
    void walkingUpToTheElevatorSendsTheSnapshotThoughItIsPresentedBeforeTheEmitterIsReturned() throws Exception {
        gateway.registerPendingCall(new Floor(4));
        gateway.registerPendingCall(new Floor(2));

        MvcResult stream = openStream();

        assertThat(eventsOf(stream))
                .contains("event:snapshot")
                .contains("{\"pendingCalls\":[2,4]}");
    }

    @Test
    void callingTheElevatorAnswersNoContentAndSendsTheCallAsPending() throws Exception {
        MvcResult stream = openStream();

        mockMvc.perform(post("/elevator/calls").param("floor", "3"))
                .andExpect(status().isNoContent());

        assertThat(eventsOf(stream))
                .contains("event:call-pending")
                .contains("{\"floor\":3}");
        assertThat(gateway.loadPendingCalls()).containsExactly(new Floor(3));
    }

    @Test
    void callingTheElevatorTwiceSendsTheCallAsPendingBothTimes() throws Exception {
        MvcResult stream = openStream();

        mockMvc.perform(post("/elevator/calls").param("floor", "3"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/elevator/calls").param("floor", "3"))
                .andExpect(status().isNoContent());

        assertThat(eventsOf(stream)).containsSubsequence("event:call-pending", "event:call-pending");
        assertThat(gateway.loadPendingCalls()).containsExactly(new Floor(3));
    }

    @Test
    void aFloorWhichDoesNotExistIsPresentedAsAFailureAndNotRegistered() throws Exception {
        MvcResult stream = openStream();

        mockMvc.perform(post("/elevator/calls").param("floor", "9"))
                .andExpect(status().isNoContent());

        assertThat(eventsOf(stream))
                .contains("event:failure")
                .doesNotContain("event:call-pending");
        assertThat(gateway.loadPendingCalls()).isEmpty();
    }

    @Test
    void aFloorWhichIsNotANumberIsABadRequest() throws Exception {
        mockMvc.perform(post("/elevator/calls").param("floor", "top"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aCallMadeAfterThePageHasGoneIsStillRegistered() throws Exception {
        // an emitter which no request holds, completed: sending to it fails
        openEmitter.open().complete();

        mockMvc.perform(post("/elevator/calls").param("floor", "5"))
                .andExpect(status().isNoContent());

        assertThat(gateway.loadPendingCalls()).containsExactly(new Floor(5));
    }

    private MvcResult openStream() throws Exception {
        return mockMvc.perform(get("/elevator/events"))
                .andExpect(request().asyncStarted())
                .andReturn();
    }

    private String eventsOf(MvcResult stream) throws Exception {
        return stream.getResponse().getContentAsString();
    }

}
