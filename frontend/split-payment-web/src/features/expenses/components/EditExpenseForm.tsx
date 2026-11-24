import { useState } from "react";
import type { Group } from "@/features/groups/api/groupsApi";
import {
  updateExpense,
  type Expense,
} from "@/features/expenses/api/expensesApi";
import { Button } from "@/components/ui/button";

interface EditExpenseFormProps {
  group: Group;
  expense: Expense;
  onUpdated: (expense: Expense) => void;
  onCancel: () => void;
}

export function EditExpenseForm({
  group,
  expense,
  onUpdated,
  onCancel,
}: EditExpenseFormProps) {
  const [description, setDescription] = useState(
    expense.description
  );
  const [amount, setAmount] = useState(
    String(expense.amount)
  );
  const [paidBy, setPaidBy] = useState(expense.paidBy);
  const [participants, setParticipants] = useState<string[]>(
    expense.splits.map((split) => split.userId)
  );

  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function toggleParticipant(userId: string) {
    setParticipants((current) =>
      current.includes(userId)
        ? current.filter((id) => id !== userId)
        : [...current, userId]
    );
  }

  async function handleSubmit(
    event: React.FormEvent<HTMLFormElement>
  ) {
    event.preventDefault();

    const parsedAmount = Number(amount.replace(",", "."));

    if (
      !description.trim() ||
      !Number.isFinite(parsedAmount) ||
      parsedAmount <= 0
    ) {
      setError("Podaj poprawny opis i kwotę.");
      return;
    }

    if (participants.length === 0) {
      setError("Wybierz co najmniej jednego uczestnika.");
      return;
    }

    if (!participants.includes(paidBy)) {
      setError("Osoba płacąca musi być uczestnikiem wydatku.");
      return;
    }

    setSaving(true);
    setError(null);

    try {
      const updated = await updateExpense(
        group.id,
        expense.id,
        {
          description: description.trim(),
          amount: parsedAmount,
          paidBy,
          participants,
        }
      );

      onUpdated(updated);
    } catch {
      setError("Nie udało się zaktualizować wydatku.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <form
      onSubmit={handleSubmit}
      className="mt-4 space-y-4 rounded-xl border border-white/10 bg-slate-950/40 p-4"
    >
      <h5 className="font-semibold text-white">
        Edytuj wydatek
      </h5>

      <div className="space-y-1.5">
        <label
          htmlFor={`description-${expense.id}`}
          className="text-sm text-slate-300"
        >
          Opis
        </label>
        <input
          id={`description-${expense.id}`}
          value={description}
          onChange={(event) =>
            setDescription(event.target.value)
          }
          required
          maxLength={255}
          disabled={saving}
          className="w-full rounded-lg border border-white/15 bg-slate-900 px-3 py-2 text-white outline-none focus:border-teal-400"
        />
      </div>

      <div className="space-y-1.5">
        <label
          htmlFor={`amount-${expense.id}`}
          className="text-sm text-slate-300"
        >
          Kwota
        </label>
        <input
          id={`amount-${expense.id}`}
          type="text"
          inputMode="decimal"
          value={amount}
          onChange={(event) =>
            setAmount(event.target.value)
          }
          required
          disabled={saving}
          className="w-full rounded-lg border border-white/15 bg-slate-900 px-3 py-2 text-white outline-none focus:border-teal-400"
        />
      </div>

      <div className="space-y-1.5">
        <label
          htmlFor={`paid-by-${expense.id}`}
          className="text-sm text-slate-300"
        >
          Kto zapłacił?
        </label>
        <select
          id={`paid-by-${expense.id}`}
          value={paidBy}
          onChange={(event) =>
            setPaidBy(event.target.value)
          }
          disabled={saving}
          className="w-full rounded-lg border border-white/15 bg-slate-900 px-3 py-2 text-white"
        >
          {group.members.map((member) => (
            <option
              key={member.userId}
              value={member.userId}
            >
              {member.displayName}
            </option>
          ))}
        </select>
      </div>

      <fieldset className="space-y-2">
        <legend className="text-sm text-slate-300">
          Uczestnicy
        </legend>

        <div className="grid gap-2 sm:grid-cols-2">
          {group.members.map((member) => (
            <label
              key={member.userId}
              className="flex cursor-pointer items-center gap-2 rounded-lg border border-white/10 bg-white/5 p-3 text-sm text-slate-200"
            >
              <input
                type="checkbox"
                checked={participants.includes(member.userId)}
                onChange={() =>
                  toggleParticipant(member.userId)
                }
                disabled={saving}
                className="accent-teal-400"
              />
              {member.displayName}
            </label>
          ))}
        </div>
      </fieldset>

      {error && (
        <p role="alert" className="text-sm text-red-400">
          {error}
        </p>
      )}

      <div className="flex justify-end gap-2">
        <Button
          type="button"
          variant="outline"
          onClick={onCancel}
          disabled={saving}
        >
          Anuluj
        </Button>

        <Button
          type="submit"
          disabled={saving}
          className="bg-teal-400 text-slate-950 hover:bg-teal-300"
        >
          {saving ? "Zapisywanie..." : "Zapisz zmiany"}
        </Button>
      </div>
    </form>
  );
}