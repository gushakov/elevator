/**
 * An elevator serving the floors of a building: the goals people pursue with it. One
 * sub-package per summary goal, holding the input port, the use case and the presenter
 * output port. Each step the person takes is one {@code void} method of the input port,
 * named after the actor and the step. The steps of the system are not methods: they are
 * the outcomes of the one interaction which the scheduled thread calls, "clock ticks".
 */
package com.github.elevator.core.usecase;
