const API_BASE = '/api/v1';

async function request(path, options = {}) {
  const response = await fetch(`${API_BASE}${path}`, {
    headers: {
      'Content-Type': 'application/json',
      ...(options.headers || {}),
    },
    ...options,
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
