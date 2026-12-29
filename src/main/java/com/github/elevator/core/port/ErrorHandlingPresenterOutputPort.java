package com.github.elevator.core.port;

/**
 * What every presenter can do: present an error which no interaction has named. It is the
 * fallback of the outermost {@code catch} of an interaction, never a first choice.
 */
public interface ErrorHandlingPresenterOutputPort {

    void presentError(Exception e);

}
