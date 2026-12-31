package com.github.elevator.core.model.elevator;

import com.github.elevator.core.model.InvalidDomainObjectError;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SituationTest {

    static final Instant THEN = Instant.parse("2026-01-01T12:00:00Z");

    @Test
    void aMovingCarWithoutTheInstantOfItsArrivalCannotBeBuilt() {
        assertThatThrownBy(() -> new Situation.Moving(null))
                .isInstanceOf(InvalidDomainObjectError.class);
    }

    @Test
    void openDoorsWithoutTheInstantSinceWhichTheyAreOpenCannotBeBuilt() {
        assertThatThrownBy(() -> new Situation.StoppedDoorsOpen(null))
                .isInstanceOf(InvalidDomainObjectError.class);
    }

    @Test
    void aCarHasArrivedFromTheInstantOfItsArrivalOn() {
        Situation.Moving moving = new Situation.Moving(THEN);

        assertThat(moving.hasArrivedAt(THEN.minusMillis(1))).isFalse();
        assertThat(moving.hasArrivedAt(THEN)).isTrue();
        assertThat(moving.hasArrivedAt(THEN.plusMillis(1))).isTrue();
    }

    @Test
    void theTimeLeftIsWhatSeparatesNowFromTheArrival() {
        Situation.Moving moving = new Situation.Moving(THEN);

        assertThat(moving.timeLeftAt(THEN.minusMillis(1400))).isEqualTo(Duration.ofMillis(1400));
    }

    /*
        The car is noticed at a floor a little after it arrived. Until then it has no time
        left, not less than none.
     */
    @Test
    void noTimeIsLeftOnceTheArrivalIsReached() {
        Situation.Moving moving = new Situation.Moving(THEN);

        assertThat(moving.timeLeftAt(THEN)).isEqualTo(Duration.ZERO);
        assertThat(moving.timeLeftAt(THEN.plusMillis(70))).isEqualTo(Duration.ZERO);
    }

    @Test
    void doorsHaveBeenOpenForATimeFromTheInstantItHasElapsedOn() {
        Situation.StoppedDoorsOpen open = new Situation.StoppedDoorsOpen(THEN);
        Duration dwell = Duration.ofSeconds(4);

        assertThat(open.hasBeenOpenFor(dwell, THEN)).isFalse();
        assertThat(open.hasBeenOpenFor(dwell, THEN.plus(dwell).minusMillis(1))).isFalse();
        assertThat(open.hasBeenOpenFor(dwell, THEN.plus(dwell))).isTrue();
    }

    @Test
    void twoSituationsAreEqualWhenTheyAreTheSameCaseAtTheSameInstant() {
        assertThat(new Situation.Moving(THEN)).isEqualTo(new Situation.Moving(THEN));
        assertThat(new Situation.Moving(THEN)).isNotEqualTo(new Situation.Moving(THEN.plusMillis(1)));
        assertThat((Situation) new Situation.Moving(THEN)).isNotEqualTo(new Situation.StoppedDoorsOpen(THEN));
    }

}
