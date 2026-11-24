import { useState } from "react";
import { useTranslation } from "react-i18next";
import type { Group } from "@/features/groups/api/groupsApi";
import { AddGroupMemberForm } from "@/features/members/components/AddGroupMemberForm";
import { Button } from "@/components/ui/button";

interface GroupMembersProps {
  group: Group;
  onMemberAdded: () => void;
}

export function GroupMembers({
  group,
  onMemberAdded,
}: GroupMembersProps) {
  const { t, i18n } = useTranslation();
  const [showForm, setShowForm] = useState(false);

  const locale = i18n.resolvedLanguage?.startsWith("pl")
    ? "pl-PL"
    : "en-US";

  function handleAdded() {
    setShowForm(false);
    onMemberAdded();
  }

  return (
    <section className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h3 className="text-xl font-semibold text-white">
          {t("groups.membersTitle")}
        </h3>

        {!showForm && (
          <Button
            type="button"
            onClick={() => setShowForm(true)}
            className="bg-teal-400 text-slate-950 hover:bg-teal-300"
          >
            + {t("members.add")}
          </Button>
        )}
      </div>

      {showForm && (
        <AddGroupMemberForm
          groupId={group.id}
          onAdded={handleAdded}
          onCancel={() => setShowForm(false)}
        />
      )}

      {group.members.length === 0 ? (
        <p className="text-slate-400">
          {t("groups.noMembers")}
        </p>
      ) : (
        <div className="space-y-3">
          {group.members.map((member) => (
            <div
              key={member.userId}
              className="flex items-center gap-4 rounded-xl border border-white/10 bg-white/5 p-4"
            >
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-violet-400/10 text-violet-300">
                👤
              </div>

              <div className="min-w-0">
                <p className="break-words text-sm font-medium text-white">
                  {member.displayName ||
                    t("common.unknownUser")}
                </p>

                <p className="mt-1 text-xs text-slate-400">
                  {t("groups.joinedAt")}:{" "}
                  {new Date(member.joinedAt).toLocaleDateString(
                    locale
                  )}
                </p>
              </div>
            </div>
          ))}
        </div>
      )}
    </section>
  );
}
