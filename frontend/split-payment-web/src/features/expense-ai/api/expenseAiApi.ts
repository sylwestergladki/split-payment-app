import { apiClient } from "../../../api/apiClient";

export interface ParsedExpense {
  groupId: string;
  description: string;
  amount: number;
  currency: string;
  paidBy: string;
  participants: string[];
}

export function parseExpense(text: string): Promise<ParsedExpense> {
  return apiClient<ParsedExpense>("/expenses/parse", {
    method: "POST",
    body: JSON.stringify({ text }),
  });
}

export async function createExpenseFromAi(
  expense: ParsedExpense
): Promise<void> {
  await apiClient(
    `/groups/${expense.groupId}/expenses`,
    {
      method: "POST",
      body: JSON.stringify({
        description: expense.description,
        amount: expense.amount,
        currency: expense.currency,
        paidBy: expense.paidBy,
        participants: expense.participants,
      }),
    }
  );
}