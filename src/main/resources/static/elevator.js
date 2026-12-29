// The page decides nothing. A button press is a POST answered with no content, and
// whatever changes on the page arrives as a server-sent event.

const status = document.getElementById('status');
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

// Opening this connection is the person walking up to the elevator: the first event is
// the elevator as it stands.
const events = new EventSource('elevator/events');

events.addEventListener('snapshot', event => {
    const snapshot = JSON.parse(event.data);
    callButtons.forEach((button, floor) => showCall(floor, snapshot.pendingCalls.includes(floor)));
    showStatus('');
});

events.addEventListener('call-pending', event => {
    showCall(JSON.parse(event.data).floor, true);
    showStatus('');
});

events.addEventListener('failure', event => {
    showStatus(JSON.parse(event.data).message, true);
});

// Raised by the browser when the connection fails. It reconnects by itself, and the new
// connection starts with a snapshot.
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
