package com.github.elevator.infrastructure.adapter.web;

import com.github.elevator.core.model.elevator.Direction;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.model.elevator.Situation;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.core.port.time.TimeOperationsOutputPort;
import com.github.elevator.core.usecase.ride.PersonTakesElevatorRideInputPort;
import com.github.elevator.infrastructure.AbstractCommittingIT;
import com.jayway.jsonpath.JsonPath;
import lombok.Value;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

import static com.github.elevator.core.model.elevator.Elevator.DWELL_TIME;
import static com.github.elevator.core.model.elevator.Elevator.TRAVEL_TIME;
import static com.github.elevator.core.model.elevator.Situation.StoppedDoorsClosed.STOPPED_DOORS_CLOSED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The interactions from the stimulus to the event, against a real PostgreSQL. An
 * interaction commits here, and the elevator is put back after each test.
 *
 * <p>The gateway is the real one, under a spy. The spy is what lets a test have somebody
 * else change the elevator exactly between the load and the save of an interaction, which
 * is where a call, or a tick, loses a version conflict.
 *
 * <p>The clock is the test's. It shows the time a test gives it, and it ticks when a test
 * says so: no scheduled thread runs here.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ElevatorControllerIT extends AbstractCommittingIT {

    @Autowired
    MockMvc mockMvc;

    @MockitoSpyBean
    PersistenceGatewayOutputPort gateway;

    @MockitoBean
    TimeOperationsOutputPort clock;

    @Autowired
    ObjectProvider<PersonTakesElevatorRideInputPort> useCase;

    @Autowired
    OpenEmitter openEmitter;

    static final Instant NOON = Instant.parse("2026-01-01T12:00:00Z");

    @BeforeEach
    void theClockShowsNoonAndStandsStill() {
        theTimeIs(NOON);
    }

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
        Most ticks: nothing is due, nothing is written, and the page is told nothing.
     */
    @Test
    void aTickOnWhichNothingIsDueSendsNothingAndWritesNothing() throws Exception {
        MvcResult stream = openStream();

        theClockTicks();

        assertThat(eventsOf(stream)).extracting(SentEvent::getName).containsExactly("snapshot");
        verify(gateway, never()).saveElevator(any());
    }

    @Test
    void aTickStartsTheCarTowardsACallAndSendsItWithTheTimeItHasLeft() throws Exception {
        MvcResult stream = openStream();
        mockMvc.perform(post("/elevator/calls").param("floor", "3"))
                .andExpect(status().isNoContent());

        theClockTicks();

        assertThat(eventsOf(stream)).extracting(SentEvent::getName)
                .containsExactly("snapshot", "call-pending", "car-started");
        SentEvent callPending = eventsOf(stream).get(1);
        SentEvent carStarted = eventsOf(stream).getLast();
        assertThat(carStarted.version()).isEqualTo(callPending.version() + 1);
        assertThat(carStarted.carFloor()).isEqualTo(1);
        assertThat(carStarted.doors()).isEqualTo("closed");
        assertThat(carStarted.toFloor()).isEqualTo(2);
        assertThat(carStarted.millisLeft()).isEqualTo(TRAVEL_TIME.toMillis());
        assertThat(carStarted.millisPerFloor()).isEqualTo(TRAVEL_TIME.toMillis());
        assertThat(carStarted.pendingCalls()).containsExactly(3);

        Elevator stored = gateway.loadElevator();
        assertThat(stored.getSituation()).isEqualTo(new Situation.Moving(NOON.plus(TRAVEL_TIME)));
        assertThat(stored.getDirection()).isEqualTo(Direction.UP);
    }

    /*
        Every step of the system, each on a tick of its own, from the call to the doors
        closing again: five events, each with the elevator at the next version.
     */
    @Test
    void everyStepOfTheSystemIsSentAsAnEventOfItsOwnWithTheElevatorAsItStandsThen() throws Exception {
        MvcResult stream = openStream();
        mockMvc.perform(post("/elevator/calls").param("floor", "3"))
                .andExpect(status().isNoContent());

        theClockTicks();
        theTimeIs(NOON.plus(TRAVEL_TIME));
        theClockTicks();
        theTimeIs(NOON.plus(TRAVEL_TIME).plus(TRAVEL_TIME));
        theClockTicks();
        theClockTicks();
        theTimeIs(NOON.plus(TRAVEL_TIME).plus(TRAVEL_TIME).plus(DWELL_TIME));
        theClockTicks();

        List<SentEvent> events = eventsOf(stream);
        assertThat(events).extracting(SentEvent::getName).containsExactly(
                "snapshot", "call-pending",
                "car-started", "floor-passed", "car-stopped", "doors-opened", "doors-closed");
        assertThat(events).extracting(SentEvent::version)
                .containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 7L);

        SentEvent floorPassed = events.get(3);
        assertThat(floorPassed.carFloor()).isEqualTo(2);
        assertThat(floorPassed.toFloor()).isEqualTo(3);
        assertThat(floorPassed.millisLeft()).isEqualTo(TRAVEL_TIME.toMillis());

        SentEvent carStopped = events.get(4);
        assertThat(carStopped.carFloor()).isEqualTo(3);
        assertThat(carStopped.isMoving()).isFalse();
        assertThat(carStopped.doors()).isEqualTo("closed");
        assertThat(carStopped.pendingCalls()).containsExactly(3);

        SentEvent doorsOpened = events.get(5);
        assertThat(doorsOpened.doors()).isEqualTo("open");
        assertThat(doorsOpened.pendingCalls()).isEmpty();

        SentEvent doorsClosed = events.get(6);
        assertThat(doorsClosed.doors()).isEqualTo("closed");
        assertThat(doorsClosed.isMoving()).isFalse();

        Elevator stored = gateway.loadElevator();
        assertThat(stored.getCarFloor()).isEqualTo(new Floor(3));
        assertThat(stored.getSituation()).isEqualTo(STOPPED_DOORS_CLOSED);
        assertThat(stored.getPendingCalls()).isEmpty();
    }

    /*
        The page is told how long the car still has to go, as of when it is told: never
        the instant of the arrival, which it could not read on its own clock.
     */
    @Test
    void walkingUpWhileTheCarIsUnderWaySendsTheTimeItHasLeftThen() throws Exception {
        mockMvc.perform(post("/elevator/calls").param("floor", "3"))
                .andExpect(status().isNoContent());
        theClockTicks();

        theTimeIs(NOON.plus(Duration.ofMillis(500)));
        SentEvent underWay = eventsOf(openStream()).getFirst();

        assertThat(underWay.getName()).isEqualTo("snapshot");
        assertThat(underWay.carFloor()).isEqualTo(1);
        assertThat(underWay.toFloor()).isEqualTo(2);
        assertThat(underWay.millisLeft()).isEqualTo(TRAVEL_TIME.toMillis() - 500);

        // the car has arrived, and no tick has noticed it yet: it has no time left, not less
        theTimeIs(NOON.plus(TRAVEL_TIME).plus(Duration.ofMillis(50)));
        SentEvent arrived = eventsOf(openStream()).getFirst();

        assertThat(arrived.toFloor()).isEqualTo(2);
        assertThat(arrived.millisLeft()).isZero();
    }

    /*
        A tick is about to start the car towards floor 4. Somebody calls from floor 1,
        where the car stands, after the tick has loaded the elevator. The save of the tick
        is refused by the database, and the tick gives up: nothing is sent. The next tick
        decides on the elevator as it is then, and what is due there is opening the doors.
     */
    @Test
    void aTickWhichLosesAVersionConflictGivesUpAndTheNextTickDecidesAgain() throws Exception {
        MvcResult stream = openStream();
        mockMvc.perform(post("/elevator/calls").param("floor", "4"))
                .andExpect(status().isNoContent());
        somebodyElseCallsAfterEachOfTheNextLoadsFrom(1);

        theClockTicks();

        assertThat(eventsOf(stream)).extracting(SentEvent::getName).containsExactly("snapshot", "call-pending");
        Elevator afterTheLoss = gateway.loadElevator();
        assertThat(afterTheLoss.getSituation()).isEqualTo(STOPPED_DOORS_CLOSED);
        assertThat(afterTheLoss.getPendingCalls()).containsExactlyInAnyOrder(new Floor(1), new Floor(4));

        theClockTicks();

        assertThat(eventsOf(stream)).extracting(SentEvent::getName)
                .containsExactly("snapshot", "call-pending", "doors-opened");
        SentEvent doorsOpened = eventsOf(stream).getLast();
        assertThat(doorsOpened.version()).isEqualTo(afterTheLoss.getVersion() + 1);
        assertThat(doorsOpened.pendingCalls()).containsExactly(4);
    }

    private void theTimeIs(Instant now) {
        when(clock.currentTime()).thenReturn(now);
    }

    /*
        What the scheduled thread does, done here: a new use case, and "clock ticks".
     */
    private void theClockTicks() {
        useCase.getObject().clockTicks();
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

        String doors() {
            return JsonPath.read(data, "$.doors");
        }

        boolean isMoving() {
            return JsonPath.read(data, "$.travel") != null;
        }

        int toFloor() {
            return JsonPath.<Integer>read(data, "$.travel.toFloor");
        }

        long millisLeft() {
            return JsonPath.<Number>read(data, "$.travel.millisLeft").longValue();
        }

        long millisPerFloor() {
            return JsonPath.<Number>read(data, "$.travel.millisPerFloor").longValue();
        }

    }

}
