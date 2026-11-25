import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import { useTranslation } from "react-i18next";
import {
  ArrowRight,
  Check,
  RefreshCw,
  Wallet,
} from "lucide-react";

import type { Group } from "@/features/groups/api/groupsApi";
import {
  getGroupBalances,
  recordSettlement,
  type MemberBalance,
} from "@/features/balances/api/balancesApi";
import {
  getCurrentUser,
  type CurrentUser,
} from "@/features/users/api/currentUserApi";
import { Button } from "@/components/ui/button";

interface GroupBalancesProps {
  group: Group;
  refreshKey: number;
}

interface SuggestedSettlement {
  fromUserId: string;
  toUserId: string;
  amountCents: number;
}

function calculateSuggestions(
  balances: MemberBalance[]
): SuggestedSettlement[] {
  const debtors = balances
    .map((item) => ({
      userId: item.userId,
      cents: Math.max(
        0,
        -Math.round(item.balance * 100)
      ),
    }))
    .filter((item) => item.cents > 0)
    .sort((a, b) => b.cents - a.cents);

  const creditors = balances
    .map((item) => ({
      userId: item.userId,
      cents: Math.max(
        0,
        Math.round(item.balance * 100)
      ),
    }))
    .filter((item) => item.cents > 0)
    .sort((a, b) => b.cents - a.cents);

  const suggestions: SuggestedSettlement[] = [];

  let debtorIndex = 0;
  let creditorIndex = 0;

  while (
    debtorIndex < debtors.length &&
    creditorIndex < creditors.length
  ) {
    const debtor = debtors[debtorIndex];
    const creditor = creditors[creditorIndex];

    const amountCents = Math.min(
      debtor.cents,
      creditor.cents
    );

    if (amountCents > 0) {
      suggestions.push({
        fromUserId: debtor.userId,
        toUserId: creditor.userId,
        amountCents,
      });
    }

    debtor.cents -= amountCents;
    creditor.cents -= amountCents;

    if (debtor.cents === 0) debtorIndex++;
    if (creditor.cents === 0) creditorIndex++;
  }

  return suggestions;
}

export function GroupBalances({
  group,
  refreshKey,
}: GroupBalancesProps) {
  const { t, i18n } = useTranslation();

  const [balances, setBalances] =
    useState<MemberBalance[]>([]);
  const [currentUser, setCurrentUser] =
    useState<CurrentUser | null>(null);

  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [hasLoaded, setHasLoaded] = useState(false);

  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [settlingKey, setSettlingKey] =
    useState<string | null>(null);

  const requestIdRef = useRef(0);
  const settlingRef = useRef(false);

  const locale = i18n.resolvedLanguage?.startsWith("pl")
    ? "pl-PL"
    : "en-US";

  const formatAmount = (amount: number) =>
    amount.toLocaleString(locale, {
      style: "currency",
      currency: "PLN",
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    });

  const getUserName = (userId: string) =>
    group.members.find(
      (member) => member.userId === userId
    )?.displayName ?? t("balances.unknownUser");

  const loadBalances = useCallback(
    async (initial = false) => {
      const requestId = ++requestIdRef.current;

      console.log("GET BALANCES:", {
        groupId: group.id,
        refreshKey,
        requestId,
      });

      if (initial) {
        setLoading(true);
      } else {
        setRefreshing(true);
      }

      setError(null);

      try {
        const [balanceData, user] = await Promise.all([
          getGroupBalances(group.id),
          getCurrentUser(),
        ]);

        console.log("BALANCES RESPONSE:", balanceData);

        if (requestId !== requestIdRef.current) {
          return;
        }

        setBalances(balanceData);
        setCurrentUser(user);
        setHasLoaded(true);
      } catch (err) {
        console.error("Błąd pobierania sald:", err);

        if (requestId === requestIdRef.current) {
          setError("balances.loadError");
        }
      } finally {
        if (requestId === requestIdRef.current) {
          setLoading(false);
          setRefreshing(false);
        }
      }
    },
    [group.id, refreshKey]
  );

  useEffect(() => {
    setBalances([]);
    setCurrentUser(null);
    setHasLoaded(false);
    setSuccess(null);

    void loadBalances(true);

    return () => {
      requestIdRef.current++;
    };
  }, [loadBalances]);

  const suggestions = useMemo(
    () => calculateSuggestions(balances),
    [balances]
  );

  const myBalance = balances.find(
    (item) => item.userId === currentUser?.id
  )?.balance ?? 0;

  const myBalanceCents = Math.round(myBalance * 100);

  async function handleSettle(
    suggestion: SuggestedSettlement
  ) {
    if (
      !currentUser ||
      suggestion.fromUserId !== currentUser.id ||
      settlingRef.current ||
      loading ||
      refreshing ||
      error
    ) {
      return;
    }

    const amount = suggestion.amountCents / 100;
    const recipient = getUserName(suggestion.toUserId);

    const confirmed = window.confirm(
      t("balances.confirmSettlement", { amount: formatAmount(amount), recipient })
    );

    if (!confirmed) return;

    settlingRef.current = true;

    const key =
      `${suggestion.fromUserId}-${suggestion.toUserId}`;

    setSettlingKey(key);
    setError(null);
    setSuccess(null);

    try {
      await recordSettlement(
        group.id,
        suggestion.toUserId,
        amount
      );

      setSuccess("balances.settlementSuccess");
      await loadBalances();
    } catch (err) {
      console.error("Błąd zapisywania rozliczenia:", err);

      setError(
        "balances.settlementError"
      );
    } finally {
      settlingRef.current = false;
      setSettlingKey(null);
    }
  }

  if (loading && !hasLoaded) {
    return (
      <div className="rounded-2xl border border-white/10 bg-white/5 p-5 text-slate-400">
        {t("balances.loading")}
      </div>
    );
  }

  return (
    <section className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <Wallet className="h-5 w-5 text-teal-300" />

          <h3 className="text-xl font-semibold text-white">
            {t("balances.title")}
          </h3>
        </div>

        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={
            loading ||
            refreshing ||
            settlingKey !== null
          }
          onClick={() => void loadBalances()}
          className="gap-2"
        >
          <RefreshCw
            className={`h-4 w-4 ${
              refreshing ? "animate-spin" : ""
            }`}
          />
          {t("balances.refresh")}
        </Button>
      </div>

      {error && (
        <p role="alert" className="text-sm text-red-400">
          {t(error)}
        </p>
      )}

      {success && (
        <p role="status" className="text-sm text-teal-300">
          {t(success)}
        </p>
      )}

      {refreshing && (
        <p className="text-xs text-slate-400">
          {t("balances.refreshing")}
        </p>
      )}

      {hasLoaded && (
        <>
          {currentUser && (
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="rounded-2xl border border-white/10 bg-white/5 p-5">
                <p className="text-sm text-slate-400">
                  {t("balances.toPay")}
                </p>

                <p className="mt-2 text-2xl font-bold text-rose-300">
                  {formatAmount(
                    Math.max(0, -myBalanceCents) / 100
                  )}
                </p>
              </div>

              <div className="rounded-2xl border border-white/10 bg-white/5 p-5">
                <p className="text-sm text-slate-400">
                  {t("balances.toReceive")}
                </p>

                <p className="mt-2 text-2xl font-bold text-teal-300">
                  {formatAmount(
                    Math.max(0, myBalanceCents) / 100
                  )}
                </p>
              </div>
            </div>
          )}

          <div className="rounded-2xl border border-white/10 bg-white/5 p-5">
            <h4 className="mb-4 font-semibold text-white">
              {t("balances.memberBalances")}
            </h4>

            <div className="space-y-3">
              {balances.map((item) => {
                const cents = Math.round(
                  item.balance * 100
                );

                return (
                  <div
                    key={item.userId}
                    className="flex items-center justify-between gap-3"
                  >
                    <span className="text-sm text-slate-200">
                      {getUserName(item.userId)}

                      {item.userId === currentUser?.id && (
                        <span className="ml-1 text-slate-500">
                          ({t("balances.you")})
                        </span>
                      )}
                    </span>

                    <span
                      className={`font-semibold ${
                        cents > 0
                          ? "text-teal-300"
                          : cents < 0
                            ? "text-rose-300"
                            : "text-slate-400"
                      }`}
                    >
                      {cents > 0 ? "+" : ""}
                      {formatAmount(cents / 100)}
                    </span>
                  </div>
                );
              })}
            </div>
          </div>

          <div className="space-y-3">
            <h4 className="font-semibold text-white">
              {t("balances.suggestedSettlements")}
            </h4>

            {!error && suggestions.length === 0 ? (
              <div className="flex items-center gap-3 rounded-xl border border-teal-400/20 bg-teal-400/5 p-4">
                <Check className="h-5 w-5 text-teal-300" />

                <p className="text-sm text-teal-200">
                  {t("balances.allSettled")}
                </p>
              </div>
            ) : (
              suggestions.map((suggestion) => {
                const key =
                  `${suggestion.fromUserId}-${suggestion.toUserId}`;

                const canSettle =
                  currentUser?.id ===
                  suggestion.fromUserId;

                return (
                  <div
                    key={key}
                    className="rounded-xl border border-white/10 bg-white/5 p-4"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-3">
                      <div className="flex min-w-0 items-center gap-2 text-sm text-slate-200">
                        <span className="break-words font-medium">
                          {getUserName(
                            suggestion.fromUserId
                          )}
                        </span>

                        <ArrowRight className="h-4 w-4 shrink-0 text-slate-500" />

                        <span className="break-words font-medium">
                          {getUserName(
                            suggestion.toUserId
                          )}
                        </span>
                      </div>

                      <span className="font-semibold text-teal-300">
                        {formatAmount(
                          suggestion.amountCents / 100
                        )}
                      </span>
                    </div>

                    {canSettle && (
                      <Button
                        type="button"
                        disabled={
                          settlingKey !== null ||
                          refreshing ||
                          loading ||
                          error !== null
                        }
                        onClick={() =>
                          void handleSettle(suggestion)
                        }
                        className="mt-4 w-full bg-teal-400 text-slate-950 hover:bg-teal-300 sm:w-auto"
                      >
                        {settlingKey === key
                          ? t("balances.saving")
                          : t("balances.settle")}
                      </Button>
                    )}
                  </div>
                );
              })
            )}
          </div>
        </>
      )}
    </section>
  );
}