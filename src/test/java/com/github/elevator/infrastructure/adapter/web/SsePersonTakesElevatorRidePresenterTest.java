package com.github.elevator.infrastructure.adapter.web;

import com.github.elevator.core.model.elevator.Transition;
import com.github.elevator.core.port.persistence.PersistenceOperationsError;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * What the presenter does with the outcomes of a tick which send no event. The events
 * themselves are read off the stream in {@code ElevatorControllerIT}.
 *
 * <p>The clock ticks many times a second. A tick which fails is followed by many which
 * fail the same way, and the log must not fill with them.
 */
@ExtendWith(OutputCaptureExtension.class)
class SsePersonTakesElevatorRidePresenterTest {

    static final String A_TICK_FAILED = "A tick failed";
    static final String WENT_THROUGH_AGAIN = "A tick went through again";

    OpenEmitter openEmitter = mock(OpenEmitter.class);

    SsePersonTakesElevatorRidePresenter presenter;

    @BeforeEach
    void setUp() {
        presenter = new SsePersonTakesElevatorRidePresenter(openEmitter);
    }

    @Test
    void aTickOnWhichNothingIsDueSendsNothing() {
        presenter.presentNothingDue();

        verifyNoInteractions(openEmitter);
    }

    @Test
    void aTransitionWhichIsDeferredIsLoggedAndSendsNothing(CapturedOutput output) {
        presenter.presentTransitionDeferred(Transition.START_CAR);

        verifyNoInteractions(openEmitter);
        assertThat(output).contains("START_CAR lost to another change");
    }

    @Test
    void aTickWhichFailsIsLoggedAndSendsNothing(CapturedOutput output) {
        presenter.presentTickFailed(new PersistenceOperationsError("Cannot load the elevator"));

        verifyNoInteractions(openEmitter);
        assertThat(output).containsOnlyOnce(A_TICK_FAILED).contains("Cannot load the elevator");
    }

    @Test
    void ofTheTicksWhichFailInARowOnlyTheFirstIsLogged(CapturedOutput output) {
        for (int tick = 1; tick <= 50; tick++) {
            presenter.presentTickFailed(new PersistenceOperationsError("Cannot load the elevator"));
        }

        assertThat(output).containsOnlyOnce(A_TICK_FAILED);
        assertThat(output).doesNotContain(WENT_THROUGH_AGAIN);
    }

    @Test
    void theFirstTickWhichGoesThroughAgainIsLoggedWithHowManyFailedBeforeIt(CapturedOutput output) {
        for (int tick = 1; tick <= 3; tick++) {
            presenter.presentTickFailed(new PersistenceOperationsError("Cannot load the elevator"));
        }

        presenter.presentNothingDue();
        presenter.presentNothingDue();

        assertThat(output).containsOnlyOnce(WENT_THROUGH_AGAIN).contains("after 3 which failed");
    }

    @Test
    void aFailureAfterATickWentThroughIsLoggedAgain(CapturedOutput output) {
        presenter.presentTickFailed(new PersistenceOperationsError("Cannot load the elevator"));
        presenter.presentNothingDue();

        presenter.presentTickFailed(new PersistenceOperationsError("Cannot load the elevator"));

        assertThat(output.getOut().split(A_TICK_FAILED, -1)).hasSize(3);
    }

    @Test
    void aTickWhichGoesThroughWithNoneHavingFailedIsNotLogged(CapturedOutput output) {
        presenter.presentNothingDue();

        assertThat(output).doesNotContain(WENT_THROUGH_AGAIN);
    }

}
