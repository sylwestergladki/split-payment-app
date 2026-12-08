import {
  useCallback,
  useEffect,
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

import { ApiError } from "@/api/apiClient";
import type { Group } from "@/features/groups/api/groupsApi";
import {
  getGroupBalances,
  getGroupSettlementSuggestions,
  recordSettlement,
  type MemberBalance,
  type SettlementSuggestion,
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

interface PendingSettlement extends SettlementSuggestion {
  groupId: string;
  idempotencyKey: string;
}

export function GroupBalances(props: GroupBalancesProps) {
  return <GroupBalancesContent key={props.group.id} {...props} />;
}

function GroupBalancesContent({
  group,
  refreshKey,
}: GroupBalancesProps) {
  const { t, i18n } = useTranslation();

  const [balances, setBalances] =
    useState<MemberBalance[]>([]);
  const [suggestions, setSuggestions] =
    useState<SettlementSuggestion[]>([]);
  const [currentUser, setCurrentUser] =
    useState<CurrentUser | null>(null);

  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [hasLoaded, setHasLoaded] = useState(false);

  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [settlingKey, setSettlingKey] =
    useState<string | null>(null);

  const [pendingSettlement, setPendingSettlement] =
    useState<PendingSettlement | null>(null);
  const [settlementError, setSettlementError] = useState<string | null>(null);
  const pendingRef = useRef<PendingSettlement | null>(null);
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

      if (initial) {
        setLoading(true);
      } else {
        setRefreshing(true);
      }

      setError(null);

      try {
        const [balanceData, suggestionData, user] = await Promise.all([
          getGroupBalances(group.id),
          getGroupSettlementSuggestions(group.id),
          getCurrentUser(),
        ]);

        if (requestId !== requestIdRef.current) {
          return;
        }

        setBalances(balanceData);
        setSuggestions(suggestionData);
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
    setSuggestions([]);
    setCurrentUser(null);
    setHasLoaded(false);
    setSuccess(null);

    void loadBalances(true);

    return () => {
      requestIdRef.current++;
    };
  }, [loadBalances]);

  const myBalance = balances.find(
    (item) => item.userId === currentUser?.id
  )?.balance ?? 0;

  const myBalanceCents = Math.round(myBalance * 100);

  async function submitSettlement(operation: PendingSettlement) {
    if (settlingRef.current || currentUser?.id !== operation.fromUserId) return;

    settlingRef.current = true;
    setSettlingKey(`${operation.fromUserId}-${operation.toUserId}`);
    setSettlementError(null);
    setSuccess(null);

    try {
      await recordSettlement(
        operation.groupId,
        operation.toUserId,
        operation.amount,
        operation.idempotencyKey
      );
      pendingRef.current = null;
      setPendingSettlement(null);
      setSuccess("balances.settlementSuccess");
      await loadBalances();
    } catch (err) {
      console.error("Settlement request failed:", err);

      if (err instanceof ApiError && err.status === 409 &&
          err.problem?.title === "Settlement not allowed") {
        pendingRef.current = null;
        setPendingSettlement(null);
        setSettlementError("balances.settlementNotAllowed");
        await loadBalances();
      } else if (err instanceof ApiError && err.status === 409 &&
          err.problem?.title === "Idempotency key conflict") {
        setSettlementError("balances.idempotencyConflict");
      } else if (err instanceof ApiError && err.status === 503) {
        setSettlementError("balances.settlementUnavailable");
      } else {
        setSettlementError("balances.settlementUnconfirmed");
      }
    } finally {
      settlingRef.current = false;
      setSettlingKey(null);
    }
  }

  async function handleSettle(suggestion: SettlementSuggestion) {
    if (!currentUser || suggestion.fromUserId !== currentUser.id ||
        settlingRef.current || pendingRef.current || loading || refreshing || error) return;

    if (!window.confirm(t("balances.confirmSettlement", {
      amount: formatAmount(suggestion.amount),
      recipient: getUserName(suggestion.toUserId),
    }))) return;

    const operation: PendingSettlement = {
      ...suggestion,
      groupId: group.id,
      idempotencyKey: crypto.randomUUID(),
    };
    pendingRef.current = operation;
    setPendingSettlement(operation);
    await submitSettlement(operation);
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

      {settlementError && (
        <p role="alert" className="text-sm text-amber-300">
          {t(settlementError)}
        </p>
      )}

      {pendingSettlement && (
        <div className="space-y-3 rounded-xl border border-amber-400/20 bg-amber-400/5 p-4">
          <p className="text-sm text-amber-200">
            {t("balances.pendingSettlement", {
              amount: formatAmount(pendingSettlement.amount),
              recipient: getUserName(pendingSettlement.toUserId),
            })}
          </p>
          <Button
            type="button"
            variant="outline"
            disabled={settlingKey !== null || loading || refreshing ||
              currentUser?.id !== pendingSettlement.fromUserId ||
              settlementError === "balances.idempotencyConflict"}
            onClick={() => void submitSettlement(pendingSettlement)}
          >
            {t(settlingKey !== null ? "balances.saving" : "balances.retrySettlement")}
          </Button>
        </div>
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
                          suggestion.amount
                        )}
                      </span>
                    </div>

                    {canSettle && (
                      <Button
                        type="button"
                        disabled={
                          settlingKey !== null ||
                          pendingSettlement !== null ||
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