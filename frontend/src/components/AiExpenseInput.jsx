import { useEffect, useRef, useState } from "react";
import { draftError, extractExpense } from "../api/aiExpenseApi";

export default function AiExpenseInput({ onDraft }) {
  const [text, setText] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const request = useRef(null);

  // Switching to manual entry or editing an expense invalidates pending results.
  useEffect(() => () => request.current?.abort(), []);

  async function suggest() {
    if (request.current || !text.trim()) return;
    const controller = new AbortController();
    request.current = controller;
    setLoading(true);
    setError("");
    try {
      const draft = await extractExpense(text, controller.signal);
      if (!controller.signal.aborted) onDraft(draft);
    } catch (failure) {
      if (!controller.signal.aborted) setError(draftError(failure));
    } finally {
      request.current = null;
      if (!controller.signal.aborted) setLoading(false);
    }
  }

  return (
    <details className="mb-5 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-slate-800">
      <summary className="cursor-pointer font-semibold text-emerald-800">Draft with AI (optional)</summary>
      <p className="my-2">This text goes to Google Gemini if enabled. Free-tier inputs may be used to improve models. Leave out names, account details and secrets.</p>
      <textarea aria-label="Describe one expense" maxLength={500} rows={2}
        className="w-full rounded-lg border border-emerald-200 bg-white p-3"
        placeholder="Aaj lunch pe ₹150 kharch kiye" disabled={loading}
        value={text} onChange={e => setText(e.target.value)} />
      <button type="button" onClick={suggest} disabled={loading || !text.trim()}
        className="mt-2 rounded-lg bg-emerald-700 px-4 py-2 font-semibold text-white disabled:opacity-50">
        {loading ? "Preparing draft…" : "Suggest details"}
      </button>
      {error && <p role="alert" className="mt-2 text-red-800">{error} Enter details manually below.</p>}
    </details>
  );
}
