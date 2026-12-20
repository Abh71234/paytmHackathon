// Same-origin by default (Vite dev proxy locally, Spring Boot serves the UI in production).
// Set VITE_API_BASE at build time only if the API lives on a different host.
const API_BASE = import.meta.env.VITE_API_BASE || '/api/v1';

const CLIENT_ID_KEY = 'kavach-client-id';

// Random per-browser id so the backend only lists this browser's own dispute tickets.
function getClientId() {
  try {
    let id = localStorage.getItem(CLIENT_ID_KEY);
    if (!id) {
      id =
        globalThis.crypto?.randomUUID?.() ||
        `${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`;
      localStorage.setItem(CLIENT_ID_KEY, id);
    }
    return id;
  } catch {
    return 'anonymous';
  }
}

async function request(path, options = {}) {
  const { headers, ...rest } = options;
  const response = await fetch(`${API_BASE}${path}`, {
    ...rest,
    headers: {
      'Content-Type': 'application/json',
      'X-Kavach-Client-Id': getClientId(),
      ...(headers || {}),
    },
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new Error(data.error || `Request failed (${response.status})`);
  }
  return data;
}

export function fetchHealth() {
  return request('/health');
}

export function analyzeScam(payload) {
  return request('/scam/analyze', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function fetchDisputeScenarios() {
  return request('/disputes/scenarios');
}

export function analyzeDispute(payload) {
  return request('/disputes/analyze', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function submitDisputeTicket(payload) {
  return request('/disputes/submit', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function fetchDisputeTickets() {
  return request('/disputes/tickets');
}
