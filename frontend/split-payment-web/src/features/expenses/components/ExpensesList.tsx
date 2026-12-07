
import { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import {
  EllipsisVertical,
  Pencil,
  Trash2,
} from "lucide-react";

import {
  deleteExpense,
  getGroupExpenses,
  type Expense,
} from "@/features/expenses/api/expensesApi";
import type { Group } from "@/features/groups/api/groupsApi";

import { CreateExpenseForm } from "@/features/expenses/components/CreateExpenseForm";
import { EditExpenseForm } from "@/features/expenses/components/EditExpenseForm";
import { Button } from "@/components/ui/button";

interface ExpensesListProps {
  group: Group;
  onExpensesChanged?: () => void;
}

export function ExpensesList({
  group,
  onExpensesChanged,
}: ExpensesListProps) {
  const { t, i18n } = useTranslation();

  const [expenses, setExpenses] = useState<Expense[]>([]);
  const [loading, setLoading] = useState(true);
  const [errorKey, setErrorKey] = useState<string | null>(null);
  const [showForm, setShowForm] = useState(false);
  const [editingExpenseId, setEditingExpenseId] =
    useState<string | null>(null);
  const [deletingExpenseId, setDeletingExpenseId] =
    useState<string | null>(null);
  const [openMenuId, setOpenMenuId] =
    useState<string | null>(null);
  const [actionError, setActionError] =
    useState<string | null>(null);
  const [reloading, setReloading] = useState(false);

  const groupGenerationRef = useRef(0);

  const locale = i18n.resolvedLanguage?.startsWith("pl")
    ? "pl-PL"
    : "en-US";

  useEffect(() => {
    let active = true;

    groupGenerationRef.current += 1;

    setLoading(true);
    setErrorKey(null);
    setExpenses([]);
    setShowForm(false);
    setEditingExpenseId(null);
    setDeletingExpenseId(null);
    setOpenMenuId(null);
    setActionError(null);
    setReloading(false);

    getGroupExpenses(group.id)
      .then((data) => {
        if (active) {
          setExpenses(data);
        }
      })
      .catch((error) => {
        console.error("Expense loading failed:", error);

        if (active) {
          setErrorKey("expenses.loadError");
        }
      })
      .finally(() => {
        if (active) {
          setLoading(false);
        }
      });

    return () => {
      active = false;
      groupGenerationRef.current += 1;
    };
  }, [group.id]);

  function handleExpenseCreated(expense: Expense) {
    if (expense.groupId !== group.id) {
      return;
    }

    setExpenses((current) => [expense, ...current]);
    setShowForm(false);
    setErrorKey(null);
    setActionError(null);

    onExpensesChanged?.();
  }

  function handleExpenseUpdated(updated: Expense) {
    if (updated.groupId !== group.id) {
      return;
    }

    setExpenses((current) =>
      current.map((expense) =>
        expense.id === updated.id ? updated : expense
      )
    );

    setEditingExpenseId(null);
    setActionError(null);

    onExpensesChanged?.();
  }

  async function reloadExpenses(
    expenseId: string
  ): Promise<Expense | null> {
    const generation = groupGenerationRef.current;

    setReloading(true);
    setActionError(null);

    try {
      const latestExpenses = await getGroupExpenses(group.id);

      if (generation !== groupGenerationRef.current) {
        throw new Error("Group has changed");
      }

      const latestExpense =
        latestExpenses.find(
          (expense) => expense.id === expenseId
        ) ?? null;

      if (latestExpense) {
        setExpenses(latestExpenses);
      } else {
        setExpenses((current) => {
          const editingExpense = current.find(
            (expense) => expense.id === expenseId
          );

          return editingExpense
            ? [...latestExpenses, editingExpense]
            : latestExpenses;
        });
      }

      onExpensesChanged?.();

      return latestExpense;
    } finally {
      if (generation === groupGenerationRef.current) {
        setReloading(false);
      }
    }
  }

  function handleCancelEdit() {
    setEditingExpenseId(null);
  }

  async function handleDelete(expense: Expense) {
    if (
      deletingExpenseId !== null ||
      reloading ||
      editingExpenseId !== null
    ) {
      return;
    }

    const confirmed = window.confirm(
      t("expenses.confirmDelete", {
        description: expense.description,
      })
    );

    if (!confirmed) {
      return;
    }

    const generation = groupGenerationRef.current;

    setDeletingExpenseId(expense.id);
    setOpenMenuId(null);
    setActionError(null);

    try {
      await deleteExpense(group.id, expense.id);

      if (generation !== groupGenerationRef.current) {
        return;
      }

      setExpenses((current) =>
        current.filter((item) => item.id !== expense.id)
      );

      onExpensesChanged?.();
    } catch (error) {
      console.error("Expense deletion failed:", error);

      if (generation === groupGenerationRef.current) {
        setActionError("expenses.deleteError");
      }
    } finally {
      if (generation === groupGenerationRef.current) {
        setDeletingExpenseId(null);
      }
    }
  }

  function getUserName(userId: string): string {
    const member = group.members.find(
      (member) => member.userId === userId
    );

    return member?.displayName ?? t("common.unknownUser");
  }

  const totalAmount =
    expenses.reduce(
      (sum, expense) =>
        sum + Math.round(expense.amount * 100),
      0
    ) / 100;

  const formatAmount = (amount: number) =>
    amount.toLocaleString(locale, {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    });

  const actionsDisabled =
    loading ||
    reloading ||
    deletingExpenseId !== null ||
    editingExpenseId !== null ||
    showForm;

  return (
    <section className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h3 className="text-xl font-semibold text-white">
          {t("expenses.title")}
        </h3>

        {!showForm && (
          <Button
            type="button"
            disabled={actionsDisabled}
            onClick={() => {
              setEditingExpenseId(null);
              setShowForm(true);
              setOpenMenuId(null);
              setActionError(null);
            }}
            className="bg-teal-400 text-slate-950 hover:bg-teal-300"
          >
            + {t("expenses.add")}
          </Button>
        )}
      </div>

      {showForm && (
        <CreateExpenseForm
          key={group.id}
          group={group}
          onCreated={handleExpenseCreated}
          onCancel={() => setShowForm(false)}
        />
      )}

      {loading && (
        <p className="text-slate-400">
          {t("expenses.loading")}
        </p>
      )}

      {errorKey && (
        <p role="alert" className="text-red-400">
          {t(errorKey)}
        </p>
      )}

      {actionError && (
        <p role="alert" className="text-sm text-red-400">
          {t(actionError)}
        </p>
      )}

      {!loading && !errorKey && (
        <>
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="rounded-2xl border border-white/10 bg-white/5 p-5">
              <p className="text-sm text-slate-400">
                {t("expenses.total")}
              </p>

              <p className="mt-2 text-2xl font-bold text-teal-300">
                {formatAmount(totalAmount)}
              </p>
            </div>

            <div className="rounded-2xl border border-white/10 bg-white/5 p-5">
              <p className="text-sm text-slate-400">
                {t("expenses.count")}
              </p>

              <p className="mt-2 text-2xl font-bold text-white">
                {expenses.length}
              </p>
            </div>
          </div>

          {expenses.length === 0 ? (
            <div className="rounded-2xl border border-dashed border-white/15 p-8 text-center">
              <p className="text-slate-400">
                {t("expenses.empty")}
              </p>
            </div>
          ) : (
            <div className="space-y-3">
              {expenses.map((expense) => (
                <div
                  key={expense.id}
                  className="rounded-xl border border-white/10 bg-white/5 p-4"
                >
                  <div className="flex items-start justify-between gap-4">
                    <div className="min-w-0 flex-1">
                      <h4 className="break-words font-semibold text-white">
                        {expense.description}
                      </h4>

                      <p className="mt-1 text-xs text-slate-400">
                        {t("expenses.paidBy")}{" "}
                        <span className="font-medium text-slate-200">
                          {getUserName(expense.paidBy)}
                        </span>
                      </p>

                      <p className="mt-1 text-xs text-slate-500">
                        {t("expenses.participantsCount")}:{" "}
                        {expense.splits.length}
                      </p>
                    </div>

                    <div className="flex shrink-0 items-start gap-2">
                      <p className="pt-1 font-semibold text-teal-300">
                        {formatAmount(expense.amount)}
                      </p>

                      <div className="relative">
                        <button
                          type="button"
                          aria-label={t("expenses.options")}
                          aria-expanded={
                            openMenuId === expense.id
                          }
                          onClick={() =>
                            setOpenMenuId((current) =>
                              current === expense.id
                                ? null
                                : expense.id
                            )
                          }
                          disabled={actionsDisabled}
                          className="rounded-lg p-1.5 text-slate-400 transition hover:bg-white/10 hover:text-white disabled:opacity-50"
                        >
                          <EllipsisVertical className="h-5 w-5" />
                        </button>

                        {openMenuId === expense.id &&
                          !actionsDisabled && (
                            <div className="absolute right-0 z-20 mt-1 w-40 rounded-xl border border-white/10 bg-slate-800 p-1 shadow-xl">
                              <button
                                type="button"
                                onClick={() => {
                                  setEditingExpenseId(expense.id);
                                  setShowForm(false);
                                  setOpenMenuId(null);
                                  setActionError(null);
                                }}
                                className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-sm text-slate-200 hover:bg-white/10"
                              >
                                <Pencil className="h-4 w-4" />
                                {t("expenses.editAction")}
                              </button>

                              <button
                                type="button"
                                onClick={() =>
                                  void handleDelete(expense)
                                }
                                className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-sm text-red-300 hover:bg-red-500/10"
                              >
                                <Trash2 className="h-4 w-4" />
                                {t("expenses.deleteAction")}
                              </button>
                            </div>
                          )}
                      </div>
                    </div>
                  </div>

                  {deletingExpenseId === expense.id && (
                    <p className="mt-3 text-xs text-slate-400">
                      {t("expenses.deleting")}
                    </p>
                  )}

                  {editingExpenseId === expense.id && (
                    <EditExpenseForm
                      key={`${group.id}-${expense.id}`}
                      group={group}
                      expense={expense}
                      onUpdated={handleExpenseUpdated}
                      onReload={reloadExpenses}
                      onCancel={handleCancelEdit}
                    />
                  )}
                </div>
              ))}
            </div>
          )}
        </>
      )}
    </section>
  );
}
