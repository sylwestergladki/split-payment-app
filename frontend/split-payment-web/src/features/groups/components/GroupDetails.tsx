
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";

import {
  getGroupDetails,
  type Group,
} from "@/features/groups/api/groupsApi";

import { GroupMembers } from "@/features/members/components/GroupMembers";
import { ExpensesList } from "@/features/expenses/components/ExpensesList";
import { GroupBalances } from "@/features/balances/components/GroupBalances";
import { Button } from "@/components/ui/button";

interface GroupDetailsProps {
  groupId: string;
  onBack: () => void;
}

export function GroupDetails({
  groupId,
  onBack,
}: GroupDetailsProps) {
  const { t, i18n } = useTranslation();

  const [group, setGroup] = useState<Group | null>(null);
  const [loading, setLoading] = useState(true);
  const [errorKey, setErrorKey] = useState<string | null>(null);
  const [groupRefreshKey, setGroupRefreshKey] = useState(0);
  const [balancesRefreshKey, setBalancesRefreshKey] = useState(0);

  const locale = i18n.resolvedLanguage?.startsWith("pl")
    ? "pl-PL"
    : "en-US";

  useEffect(() => {
    let cancelled = false;

    async function loadGroup() {
      setLoading(true);
      setErrorKey(null);
      setGroup(null);

      try {
        const data = await getGroupDetails(groupId);

        if (!cancelled) {
          setGroup(data);
        }
      } catch (error) {
        console.error("Błąd pobierania grupy:", error);

        if (!cancelled) {
          setErrorKey("groups.detailsError");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    }

    void loadGroup();

    return () => {
      cancelled = true;
    };
  }, [groupId, groupRefreshKey]);

  function handleMemberAdded() {
    setGroupRefreshKey((current) => current + 1);
    setBalancesRefreshKey((current) => current + 1);
  }

  function handleExpensesChanged() {
    console.log("EXPENSE CHANGED");

    setBalancesRefreshKey((current) => {
      const next = current + 1;
      console.log("BALANCE REFRESH KEY:", next);
      return next;
    });
  }

  if (loading) {
    return (
      <section className="space-y-4">
        <Button type="button" variant="outline" onClick={onBack}>
          ← {t("groups.back")}
        </Button>

        <p className="text-slate-400">
          {t("groups.loadingDetails")}
        </p>
      </section>
    );
  }

  if (errorKey || !group) {
    return (
      <section className="space-y-4">
        <Button type="button" variant="outline" onClick={onBack}>
          ← {t("groups.back")}
        </Button>

        <p role="alert" className="text-red-400">
          {t(errorKey ?? "groups.detailsError")}
        </p>
      </section>
    );
  }

  return (
    <section className="space-y-8">
      <div className="space-y-4">
        <Button
          type="button"
          variant="outline"
          onClick={onBack}
          className="border-white/20 bg-white/5 text-white hover:bg-white/10 hover:text-white"
        >
          ← {t("groups.back")}
        </Button>

        <div className="rounded-2xl border border-white/10 bg-white/5 p-6">
          <p className="mb-2 text-sm font-medium text-teal-300">
            {t("groups.detailsTitle")}
          </p>

          <h2 className="text-3xl font-bold text-white">
            {group.name}
          </h2>

          <div className="mt-5 grid gap-4 text-sm sm:grid-cols-2">
            <div>
              <p className="text-slate-400">
                {t("groups.memberCount")}
              </p>

              <p className="mt-1 font-medium text-white">
                {group.members.length}
              </p>
            </div>

            <div>
              <p className="text-slate-400">
                {t("groups.createdAt")}
              </p>

              <p className="mt-1 font-medium text-white">
                {new Date(group.createdAt).toLocaleDateString(
                  locale,
                  {
                    year: "numeric",
                    month: "long",
                    day: "numeric",
                  }
                )}
              </p>
            </div>
          </div>
        </div>
      </div>

      <GroupMembers
        group={group}
        onMemberAdded={handleMemberAdded}
      />

      <GroupBalances
        group={group}
        refreshKey={balancesRefreshKey}
      />

      <ExpensesList
        group={group}
        onExpensesChanged={handleExpensesChanged}
      />
    </section>
  );
}
