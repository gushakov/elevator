package com.github.elevator.core.model.elevator;

import com.github.elevator.core.model.InvalidDomainObjectError;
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

}
