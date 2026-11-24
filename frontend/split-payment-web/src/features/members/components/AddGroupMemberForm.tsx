
import { useState, type FormEvent } from "react";
import { useTranslation } from "react-i18next";
import { addGroupMember } from "@/features/members/api/membersApi";
import { Button } from "@/components/ui/button";

interface AddGroupMemberFormProps {
  groupId: string;
  onAdded: () => void;
  onCancel: () => void;
}

const UUID_REGEX =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

export function AddGroupMemberForm({
  groupId,
  onAdded,
  onCancel,
}: AddGroupMemberFormProps) {
  const { t } = useTranslation();

  const [userId, setUserId] = useState("");
  const [saving, setSaving] = useState(false);
  const [errorKey, setErrorKey] = useState<string | null>(null);

  async function handleSubmit(
    event: FormEvent<HTMLFormElement>
  ) {
    event.preventDefault();

    const trimmedUserId = userId.trim();

    if (!UUID_REGEX.test(trimmedUserId)) {
      setErrorKey("members.invalidUserId");
      return;
    }

    setSaving(true);
    setErrorKey(null);

    try {
      await addGroupMember(groupId, {
        userId: trimmedUserId,
      });

      onAdded();
    } catch {
      setErrorKey("members.addError");
    } finally {
      setSaving(false);
    }
  }

  return (
    <form
      onSubmit={handleSubmit}
      className="space-y-4 rounded-2xl border border-teal-400/20 bg-white/5 p-5"
    >
      <div>
        <h4 className="text-lg font-semibold text-white">
          {t("members.addTitle")}
        </h4>

        <p className="mt-1 text-sm text-slate-400">
          {t("members.addDescription")}
        </p>
      </div>

      <div className="space-y-2">
        <label
          htmlFor="member-user-id"
          className="block text-sm text-slate-300"
        >
          {t("members.userId")}
        </label>

        <input
          id="member-user-id"
          type="text"
          value={userId}
          onChange={(event) => setUserId(event.target.value)}
          placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx"
          required
          disabled={saving}
          autoFocus
          className="w-full rounded-xl border border-white/15 bg-slate-950 p-3 text-white outline-none placeholder:text-slate-500 focus:border-teal-400"
        />
      </div>

      {errorKey && (
        <p role="alert" className="text-sm text-red-400">
          {t(errorKey)}
        </p>
      )}

      <div className="flex flex-wrap gap-3">
        <Button
          type="submit"
          disabled={saving}
          className="bg-teal-400 text-slate-950 hover:bg-teal-300"
        >
          {saving
            ? t("members.adding")
            : t("members.add")}
        </Button>

        <Button
          type="button"
          variant="outline"
          disabled={saving}
          onClick={onCancel}
          className="border-white/20 bg-white/5 text-white hover:bg-white/10 hover:text-white"
        >
          {t("common.cancel")}
        </Button>
      </div>
    </form>
  );
}
