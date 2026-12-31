// The page decides nothing. A button press is a POST answered with no content, and
// whatever changes on the page arrives as a server-sent event.

const status = document.getElementById('status');
const car = document.querySelector('.car');
const callButtons = new Map();

document.querySelectorAll('.call-button').forEach(button => {
    const floor = Number(button.dataset.floor);
    callButtons.set(floor, button);
    button.addEventListener('click', () => callElevator(floor));
    button.addEventListener('keydown', event => {
        if (event.key === 'Enter' || event.key === ' ') {
            event.preventDefault();
            callElevator(floor);
        }
    });
});

function callElevator(floor) {
    fetch('elevator/calls', {method: 'POST', body: new URLSearchParams({floor})})
        .then(response => {
            if (!response.ok) {
                showStatus('The call from floor ' + floor + ' was refused.', true);
            }
        })
        .catch(() => showStatus('The elevator does not answer.', true));
}

function showCall(floor, pending) {
    const button = callButtons.get(floor);
    button.classList.toggle('pending', pending);
    button.setAttribute('aria-pressed', String(pending));
}

function showStatus(message, failure = false) {
    status.textContent = message;
    status.classList.toggle('failure', failure);
}

// Every event about the elevator carries the whole elevator and its version, so there is
// one way to draw: draw the state. A state which is not newer than the one on the page is
// ignored. Events are sent after commits, by threads which do not wait for one another,
// so a snapshot or an event may arrive after a later one; the later one already holds
// whatever the earlier one would have shown.
let drawnVersion = 0;

function draw(elevator) {
    if (elevator.version <= drawnVersion) {
        return;
    }
    drawnVersion = elevator.version;
    callButtons.forEach((button, floor) => showCall(floor, elevator.pendingCalls.includes(floor)));
    car.classList.toggle('doors-open', elevator.doors === 'open');
    placeCar(elevator);
}

// The car is drawn at floor 1, and a floor is 100 units high. A floor need not be a whole
// number here: a car under way is between two.
function at(floor) {
    return 'translateY(' + (1 - floor) * 100 + 'px)';
}

// Where the car is drawn follows from the state alone, never from where it was drawn
// before: a page which opens while the car is under way then shows what a page which was
// open all along shows.
//
// A car which is stopped is put at its floor. A car which is moving is first put where it
// is now, between the floor it left and the next: as far along as the time it has left
// says. From there it moves to the next floor at a constant speed, for exactly the time it
// has left. The elevator owns the timing: the page is told how long, never when.
function placeCar(elevator) {
    const travel = elevator.travel;
    car.style.transition = 'none';
    if (!travel) {
        car.style.transform = at(elevator.carFloor);
        return;
    }
    const gone = Math.min(1, Math.max(0, 1 - travel.millisLeft / travel.millisPerFloor));
    car.style.transform = at(elevator.carFloor + (travel.toFloor - elevator.carFloor) * gone);
    // Reading the style back makes the browser take in where the car is now. Without it,
    // the two positions set here would count as one change, and the car would move from
    // wherever it was drawn before.
    void getComputedStyle(car).transform;
    car.style.transition = 'transform ' + travel.millisLeft + 'ms linear';
    car.style.transform = at(travel.toFloor);
}

// Opening this connection is the person walking up to the elevator: the first event is
// the elevator as it stands.
const events = new EventSource('elevator/events');

// A new connection starts over: whatever it sends first is drawn. The browser reconnects
// by itself, and the versions may have started again in the meantime.
events.onopen = () => {
    drawnVersion = 0;
};

// What happened is in the name of the event. Every one of them is shown the same way: by
// drawing the elevator it carries.
//
// These two answer something the person did, so they also clear what the status line said.
['snapshot', 'call-pending'].forEach(name => events.addEventListener(name, event => {
    draw(JSON.parse(event.data));
    showStatus('');
}));

// These are what the elevator does by itself, on a tick of its clock. They answer nobody,
// and leave the status line alone: a failure the person was told about stays readable
// while the car goes on.
['car-started', 'floor-passed', 'car-stopped', 'doors-opened', 'doors-closed']
    .forEach(name => events.addEventListener(name, event => draw(JSON.parse(event.data))));

events.addEventListener('failure', event => {
    showStatus(JSON.parse(event.data).message, true);
});

// Raised by the browser when the connection fails. It reconnects by itself, and the new
// connection starts with the elevator as it stands.
events.onerror = () => showStatus('Connection lost. Reconnecting.', true);

// Leaving the page closes the stream, so that the browser does not report it as
// interrupted. A page which the browser brings back from its back/forward cache has no
// stream any more: it is loaded afresh, and starts with a snapshot.
window.addEventListener('pagehide', () => events.close());
window.addEventListener('pageshow', event => {
    if (event.persisted) {
        location.reload();
    }
});
