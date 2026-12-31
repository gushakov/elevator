/**
 * The elevator: the car and what it is doing, what is pending, and the version under which
 * all of it is stored. It is the one aggregate, because every decision about the elevator
 * reads the same facts. Its transitions are here too: when each is due and what it changes
 * are laws of the elevator, true under any use case.
 */
package com.github.elevator.core.model.elevator;
