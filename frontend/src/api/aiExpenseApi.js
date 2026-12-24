import axiosInstance from "./axiosInstance.js";

export async function extractExpense(text, signal) {
  const { data } = await axiosInstance.post("/expenses/ai/extract",
    { text: text.trim() }, { signal, timeout: 12000 });
  if (data?.requiresConfirmation !== true || !Array.isArray(data.clarifications)
      || !data.clarifications.every(item => typeof item === "string")
      || typeof data.category !== "string"
      || typeof (data.description ?? "") !== "string"
      || typeof (data.expenseDate ?? "") !== "string"
      || (data.amount != null && (!Number.isFinite(data.amount) || data.amount <= 0))) {
    throw new Error("Invalid draft");
  }
  return data;
}

export function draftError(error) {
  const status = error.response?.status;
  if (status === 429) return "AI limit reached.";
  if (status === 400) return "Use only expense details without sensitive information.";
  if (status === 504 || error.code === "ECONNABORTED") return "AI timed out.";
  if (status === 502) return "Could not read the AI response.";
  return "AI is unavailable.";
}
