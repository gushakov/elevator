/**
 * An elevator serving the floors of a building: the goals people pursue with it. One
 * sub-package per summary goal, holding the input port, the use case and the presenter
 * output port. Each step of a scenario is one {@code void} method of the input port, named
 * after the step and its actor. The system is an actor too.
 */
package com.github.elevator.core.usecase;
