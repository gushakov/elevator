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
    placeCar(elevator.carFloor);
}

// The car is drawn at floor 1, and a floor is 100 units high.
function placeCar(floor) {
    car.style.transform = 'translateY(' + (1 - floor) * 100 + 'px)';
}

// Opening this connection is the person walking up to the elevator: the first event is
// the elevator as it stands.
const events = new EventSource('elevator/events');

// A new connection starts over: whatever it sends first is drawn. The browser reconnects
// by itself, and the versions may have started again in the meantime.
events.onopen = () => {
    drawnVersion = 0;
};

// What happened is in the name of the event. For now every one of them is shown the same
// way: by drawing the elevator it carries.
['snapshot', 'call-pending'].forEach(name => events.addEventListener(name, event => {
    draw(JSON.parse(event.data));
    showStatus('');
}));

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
