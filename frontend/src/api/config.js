export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api';

export function emitKuizuDataUpdated() {
  window.dispatchEvent(new CustomEvent('kuizu:data-updated'));
}

export function askKuizuAi(prompt) {
  window.dispatchEvent(new CustomEvent('kuizu:ask-ai', { detail: { prompt } }));
}
