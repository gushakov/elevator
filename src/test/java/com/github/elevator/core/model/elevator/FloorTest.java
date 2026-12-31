package com.github.elevator.core.model.elevator;

import com.github.elevator.core.model.InvalidDomainObjectError;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FloorTest {

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5})
    void aFloorTheCarServesIsValid(int number) {
        Floor floor = new Floor(number);

        assertThat(floor.getNumber()).isEqualTo(number);
        assertThat(floor).isEqualTo(new Floor(number));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 6})
    void aFloorTheCarDoesNotServeCannotBeBuilt(int number) {
        assertThatThrownBy(() -> new Floor(number))
                .isInstanceOf(InvalidDomainObjectError.class)
                .hasMessageContaining(String.valueOf(number));
    }

    @Test
    void theNextFloorIsTheOneAboveGoingUpAndTheOneBelowGoingDown() {
        assertThat(new Floor(3).next(Direction.UP)).isEqualTo(new Floor(4));
        assertThat(new Floor(3).next(Direction.DOWN)).isEqualTo(new Floor(2));
    }

    @Test
    void thereIsNoFloorAboveTheHighestNorBelowTheLowest() {
        assertThatThrownBy(() -> new Floor(Floor.HIGHEST).next(Direction.UP))
                .isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new Floor(Floor.LOWEST).next(Direction.DOWN))
                .isInstanceOf(InvalidDomainObjectError.class);
    }

    @Test
    void aFloorIsBeyondAnotherWhenACarTravellingThatWayHasItAhead() {
        Floor third = new Floor(3);

        assertThat(new Floor(4).isBeyond(third, Direction.UP)).isTrue();
        assertThat(new Floor(2).isBeyond(third, Direction.UP)).isFalse();
        assertThat(new Floor(2).isBeyond(third, Direction.DOWN)).isTrue();
        assertThat(new Floor(4).isBeyond(third, Direction.DOWN)).isFalse();
        assertThat(third.isBeyond(third, Direction.UP)).isFalse();
        assertThat(third.isBeyond(third, Direction.DOWN)).isFalse();
    }

}
