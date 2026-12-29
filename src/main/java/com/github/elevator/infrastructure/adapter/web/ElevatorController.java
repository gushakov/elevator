package com.github.elevator.infrastructure.adapter.web;

import com.github.elevator.core.usecase.ride.PersonTakesElevatorRideInputPort;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Turns what the person does on the page into interactions, one per request. No method
 * answers with an outcome: every visible change reaches the page as a server-sent event.
 */
@RestController
@RequestMapping("/elevator")
@RequiredArgsConstructor
public class ElevatorController {

    private final ObjectProvider<PersonTakesElevatorRideInputPort> useCase;
    private final OpenEmitter openEmitter;

    /*
        Opening the channel is plumbing and stays here. The interaction runs before the
        emitter is returned: what it presents is kept by the emitter and reaches the page
        first.
     */
    @GetMapping(path = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter personWalksUpToElevator() {
        SseEmitter emitter = openEmitter.open();
        useCase.getObject().personWalksUpToElevator();
        return emitter;
    }

    @PostMapping("/calls")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void personCallsElevator(@RequestParam int floor) {
        useCase.getObject().personCallsElevator(floor);
    }

}
