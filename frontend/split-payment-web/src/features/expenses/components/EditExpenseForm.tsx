import { useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { RefreshCw } from "lucide-react";
import { ApiError } from "@/api/apiClient";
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
  onReload: (expenseId: string) => Promise<Expense | null>;
  onCancel: () => void;
}

export function EditExpenseForm({
  group,
  expense,
  onUpdated,
  onReload,
  onCancel,
}: EditExpenseFormProps) {
  const { t } = useTranslation();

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
  const [version, setVersion] = useState(expense.version);

  const [saving, setSaving] = useState(false);
  const [reloading, setReloading] = useState(false);
  const [versionConflict, setVersionConflict] = useState(false);
  const [expenseDeleted, setExpenseDeleted] = useState(false);
  const [errorKey, setErrorKey] = useState<string | null>(null);

  const operationRef = useRef(false);

  const busy = saving || reloading;

  function toggleParticipant(userId: string) {
    setParticipants((current) =>
      current.includes(userId)
        ? current.filter((id) => id !== userId)
        : [...current, userId]
    );
  }

  async function handleReload() {
    if (operationRef.current || expenseDeleted) {
      return;
    }

    const confirmed = window.confirm(
      t("expenses.confirmReload")
    );

    if (!confirmed) {
      return;
    }

    operationRef.current = true;
    setReloading(true);
    setErrorKey(null);

    try {
      const latest = await onReload(expense.id);

      if (!latest) {
        setExpenseDeleted(true);
        setErrorKey("expenses.expenseDeleted");
        return;
      }

      setDescription(latest.description);
      setAmount(String(latest.amount));
      setPaidBy(latest.paidBy);
      setParticipants(
        latest.splits.map((split) => split.userId)
      );
      setVersion(latest.version);
      setVersionConflict(false);
    } catch (error) {
      console.error("Expense reload failed:", error);
      setErrorKey("expenses.reloadError");
    } finally {
      operationRef.current = false;
      setReloading(false);
    }
  }

  async function handleSubmit(
    event: React.FormEvent<HTMLFormElement>
  ) {
    event.preventDefault();

    if (
      operationRef.current ||
      versionConflict ||
      expenseDeleted
    ) {
      return;
    }

    const parsedAmount = Number(amount.replace(",", "."));

    if (
      !description.trim() ||
      !Number.isFinite(parsedAmount) ||
      parsedAmount < 0.01
    ) {
      setErrorKey("expenses.invalidDescriptionOrAmount");
      return;
    }

    if (participants.length === 0) {
      setErrorKey("expenses.participantsRequired");
      return;
    }

    if (!participants.includes(paidBy)) {
      setErrorKey("expenses.payerMustBeParticipant");
      return;
    }

    operationRef.current = true;
    setSaving(true);
    setErrorKey(null);

    try {
      const updated = await updateExpense(
        group.id,
        expense.id,
        {
          description: description.trim(),
          amount: parsedAmount,
          paidBy,
          participants,
          version,
        }
      );

      onUpdated(updated);
    } catch (error) {
      console.error("Expense update failed:", error);

      if (error instanceof ApiError && error.status === 409) {
        setVersionConflict(true);
        return;
      }

      setErrorKey("expenses.updateError");
    } finally {
      operationRef.current = false;
      setSaving(false);
    }
  }

  return (
    <form
      onSubmit={handleSubmit}
      className="mt-4 space-y-4 rounded-xl border border-white/10 bg-slate-950/40 p-4"
    >
      <h5 className="font-semibold text-white">
        {t("expenses.title")}
      </h5>

      <div className="space-y-1.5">
        <label
          htmlFor={`description-${expense.id}`}
          className="text-sm text-slate-300"
        >
          {t("expenses.description")}
        </label>

        <input
          id={`description-${expense.id}`}
          value={description}
          onChange={(event) =>
            setDescription(event.target.value)
          }
          required
          maxLength={255}
          disabled={busy || expenseDeleted}
          className="w-full rounded-lg border border-white/15 bg-slate-900 px-3 py-2 text-white outline-none focus:border-teal-400 disabled:opacity-50"
        />
      </div>

      <div className="space-y-1.5">
        <label
          htmlFor={`amount-${expense.id}`}
          className="text-sm text-slate-300"
        >
          {t("expenses.amount")}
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
          disabled={busy || expenseDeleted}
          className="w-full rounded-lg border border-white/15 bg-slate-900 px-3 py-2 text-white outline-none focus:border-teal-400 disabled:opacity-50"
        />
      </div>

      <div className="space-y-1.5">
        <label
          htmlFor={`paid-by-${expense.id}`}
          className="text-sm text-slate-300"
        >
          {t("expenses.paidBy")}
        </label>

        <select
          id={`paid-by-${expense.id}`}
          value={paidBy}
          onChange={(event) =>
            setPaidBy(event.target.value)
          }
          disabled={busy || expenseDeleted}
          className="w-full rounded-lg border border-white/15 bg-slate-900 px-3 py-2 text-white disabled:opacity-50"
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
          {t("expenses.participants")}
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
                disabled={busy || expenseDeleted}
                className="accent-teal-400"
              />
              {member.displayName}
            </label>
          ))}
        </div>
      </fieldset>

      {versionConflict && !expenseDeleted && (
        <div
          role="alert"
          className="space-y-3 rounded-xl border border-amber-400/30 bg-amber-400/10 p-4"
        >
          <p className="font-semibold text-amber-300">
            {t("expenses.versionConflictTitle")}
          </p>

          <p className="text-sm text-amber-200">
            {t("expenses.versionConflict")}
          </p>

          <Button
            type="button"
            variant="outline"
            onClick={() => void handleReload()}
            disabled={busy}
            className="border-amber-400/30 text-amber-200 hover:bg-amber-400/10"
          >
            <RefreshCw
              className={`mr-2 h-4 w-4 ${
                reloading ? "animate-spin" : ""
              }`}
            />

            {reloading
              ? t("expenses.reloading")
              : t("expenses.reload")}
          </Button>
        </div>
      )}

      {errorKey && (
        <p role="alert" className="text-sm text-red-400">
          {t(errorKey)}
        </p>
      )}

      <div className="flex justify-end gap-2">
        <Button
          type="button"
          variant="outline"
          onClick={onCancel}
          disabled={busy}
        >
          {t("common.cancel")}
        </Button>

        <Button
          type="submit"
          disabled={
            busy || versionConflict || expenseDeleted
          }
          className="bg-teal-400 text-slate-950 hover:bg-teal-300"
        >
          {saving
            ? t("expenses.saving")
            : t("expenses.saveChanges")}
        </Button>
      </div>
    </form>
  );
}