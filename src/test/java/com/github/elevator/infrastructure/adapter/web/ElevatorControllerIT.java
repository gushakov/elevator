package com.github.elevator.infrastructure.adapter.web;

import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.infrastructure.AbstractCommittingIT;
import com.jayway.jsonpath.JsonPath;
import lombok.Value;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The two interactions from the request to the event, against a real PostgreSQL. An
 * interaction commits here, and the elevator is put back after each test.
 *
 * <p>The gateway is the real one, under a spy. The spy is what lets a test have somebody
 * else change the elevator exactly between the load and the save of an interaction, which
 * is where a call loses a version conflict.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ElevatorControllerIT extends AbstractCommittingIT {

    @Autowired
    MockMvc mockMvc;

    @MockitoSpyBean
    PersistenceGatewayOutputPort gateway;

    @Autowired
    OpenEmitter openEmitter;

    /*
        Pins what the design relies on: the elevator is presented before the controller has
        returned the emitter, and still reaches the page.
     */
    @Test
    void walkingUpToTheElevatorSendsItAsItStandsThoughItIsPresentedBeforeTheEmitterIsReturned() throws Exception {
        Elevator stored = gateway.saveElevator(gateway.loadElevator()
                .registerCall(new Floor(4))
                .registerCall(new Floor(2)));

        MvcResult stream = openStream();

        assertThat(eventsOf(stream)).extracting(SentEvent::getName).containsExactly("snapshot");
        SentEvent snapshot = eventsOf(stream).getFirst();
        assertThat(snapshot.version()).isEqualTo(stored.getVersion());
        assertThat(snapshot.carFloor()).isEqualTo(1);
        assertThat(snapshot.pendingCalls()).containsExactly(2, 4);
    }

    @Test
    void callingTheElevatorAnswersNoContentAndSendsTheElevatorWithTheCallAtItsNewVersion() throws Exception {
        MvcResult stream = openStream();

        mockMvc.perform(post("/elevator/calls").param("floor", "3"))
                .andExpect(status().isNoContent());

        assertThat(eventsOf(stream)).extracting(SentEvent::getName).containsExactly("snapshot", "call-pending");
        SentEvent snapshot = eventsOf(stream).getFirst();
        SentEvent callPending = eventsOf(stream).getLast();
        assertThat(callPending.pendingCalls()).containsExactly(3);
        assertThat(callPending.version()).isEqualTo(snapshot.version() + 1);
        assertThat(gateway.loadElevator().getPendingCalls()).containsExactly(new Floor(3));
    }

    /*
        The second call finds its call pending and writes nothing. Its event carries the
        version the page has drawn already, so the page ignores it.
     */
    @Test
    void callingTheElevatorTwiceSendsTheCallAsPendingBothTimesAtTheSameVersion() throws Exception {
        MvcResult stream = openStream();

        mockMvc.perform(post("/elevator/calls").param("floor", "3"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/elevator/calls").param("floor", "3"))
                .andExpect(status().isNoContent());

        List<SentEvent> events = eventsOf(stream);
        assertThat(events).extracting(SentEvent::getName)
                .containsExactly("snapshot", "call-pending", "call-pending");
        assertThat(events.get(2).version()).isEqualTo(events.get(1).version());
        assertThat(gateway.loadElevator().getPendingCalls()).containsExactly(new Floor(3));
    }

    @Test
    void aFloorWhichDoesNotExistIsPresentedAsAFailureAndNotRegistered() throws Exception {
        MvcResult stream = openStream();

        mockMvc.perform(post("/elevator/calls").param("floor", "9"))
                .andExpect(status().isNoContent());

        assertThat(eventsOf(stream)).extracting(SentEvent::getName).containsExactly("snapshot", "failure");
        assertThat(gateway.loadElevator().getPendingCalls()).isEmpty();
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

        assertThat(gateway.loadElevator().getPendingCalls()).containsExactly(new Floor(5));
    }

    /*
        Somebody else calls from floor 5 after the interaction has loaded the elevator. The
        save of the interaction is refused by the database, and its transaction is rolled
        back. The second attempt loads the elevator with the call from floor 5 and adds its
        own: three saves in all, and the page is told of both calls.
     */
    @Test
    void aCallWhichLosesAVersionConflictOnceIsRegisteredOnItsSecondAttempt() throws Exception {
        MvcResult stream = openStream();
        somebodyElseCallsAfterEachOfTheNextLoadsFrom(5);

        mockMvc.perform(post("/elevator/calls").param("floor", "3"))
                .andExpect(status().isNoContent());

        verify(gateway, times(3)).saveElevator(any());
        assertThat(eventsOf(stream)).extracting(SentEvent::getName).containsExactly("snapshot", "call-pending");
        SentEvent snapshot = eventsOf(stream).getFirst();
        SentEvent callPending = eventsOf(stream).getLast();
        assertThat(callPending.pendingCalls()).containsExactly(3, 5);
        assertThat(callPending.version()).isEqualTo(snapshot.version() + 2);
        assertThat(gateway.loadElevator().getPendingCalls()).containsExactlyInAnyOrder(new Floor(3), new Floor(5));
    }

    /*
        Somebody else gets in after each of the three loads. Every attempt loses, and the
        person is told that the call was not registered: it is not.
     */
    @Test
    void aCallWhichLosesEveryAttemptIsSentAsAFailureAndNotRegistered() throws Exception {
        MvcResult stream = openStream();
        somebodyElseCallsAfterEachOfTheNextLoadsFrom(5, 1, 2);

        mockMvc.perform(post("/elevator/calls").param("floor", "3"))
                .andExpect(status().isNoContent());

        verify(gateway, times(6)).saveElevator(any());
        assertThat(eventsOf(stream)).extracting(SentEvent::getName).containsExactly("snapshot", "failure");
        assertThat(gateway.loadElevator().getPendingCalls())
                .containsExactlyInAnyOrder(new Floor(1), new Floor(2), new Floor(5));
    }

    /*
        After each of the next loads, one per floor given, a call from that floor is saved
        and committed before the load returns. Whoever asked for the load then holds an
        elevator which is no longer the stored one.
     */
    private void somebodyElseCallsAfterEachOfTheNextLoadsFrom(Integer... floors) {
        Iterator<Integer> others = Arrays.asList(floors).iterator();
        doAnswer(invocation -> {
            Elevator loaded = (Elevator) invocation.callRealMethod();
            if (others.hasNext()) {
                gateway.saveElevator(loaded.registerCall(new Floor(others.next())));
            }
            return loaded;
        }).when(gateway).loadElevator();
    }

    private MvcResult openStream() throws Exception {
        return mockMvc.perform(get("/elevator/events"))
                .andExpect(request().asyncStarted())
                .andReturn();
    }

    private List<SentEvent> eventsOf(MvcResult stream) throws Exception {
        return Arrays.stream(stream.getResponse().getContentAsString().split("\n\n"))
                .filter(event -> !event.isBlank())
                .map(SentEvent::parse)
                .toList();
    }

    /**
     * One server-sent event as the page receives it: its name and its data, which is JSON.
     */
    @Value
    static class SentEvent {

        String name;
        String data;

        static SentEvent parse(String event) {
            String name = null;
            String data = null;
            for (String line : event.split("\n")) {
                if (line.startsWith("event:")) {
                    name = line.substring("event:".length()).trim();
                } else if (line.startsWith("data:")) {
                    data = line.substring("data:".length()).trim();
                }
            }
            return new SentEvent(name, data);
        }

        long version() {
            return JsonPath.<Number>read(data, "$.version").longValue();
        }

        int carFloor() {
            return JsonPath.<Integer>read(data, "$.carFloor");
        }

        List<Integer> pendingCalls() {
            return JsonPath.read(data, "$.pendingCalls");
        }

    }

}
