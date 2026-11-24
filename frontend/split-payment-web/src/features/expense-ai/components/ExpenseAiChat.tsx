import { useEffect, useRef, useState } from "react";
import { ArrowUp, Bot, Check, Loader2, Sparkles, X } from "lucide-react";

import {
  parseExpense,
  createExpenseFromAi,
  type ParsedExpense,
} from "../api/expenseAiApi";

type ChatMessage = {
  id: number;
  role: "user" | "assistant";
  text: string;
};

const examples = [
  "Zapłaciłem za obiad 150 zł za mnie i Czarka w grupie Italia",
  "Zapłaciłem 80 zł za zakupy dla mnie i Ani w grupie Mieszkanie",
];

export function ExpenseAiChat() {
  const [text, setText] = useState("");
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [pendingExpense, setPendingExpense] = useState<ParsedExpense | null>(
    null,
  );

  const nextId = useRef(0);
  const bottomRef = useRef<HTMLDivElement>(null);

  function addMessage(role: ChatMessage["role"], message: string) {
    setMessages((previous) => [
      ...previous,
      {
        id: ++nextId.current,
        role,
        text: message,
      },
    ]);
  }

  useEffect(() => {
    if (messages.length > 0) {
      bottomRef.current?.scrollIntoView({
        behavior: "smooth",
        block: "nearest",
      });
    }
  }, [messages, pendingExpense, loading]);

  async function handleSend(value = text) {
    const message = value.trim();

    if (!message || loading || pendingExpense) {
      return;
    }

    addMessage("user", message);
    setText("");
    setLoading(true);

    try {
      const expense = await parseExpense(message);
      setPendingExpense(expense);
    } catch (error) {
      addMessage(
        "assistant",
        error instanceof Error
          ? error.message
          : "Nie udało się rozpoznać wydatku.",
      );
    } finally {
      setLoading(false);
    }
  }

  function handleReject() {
    if (saving) {
      return;
    }

    setPendingExpense(null);

    addMessage("assistant", "Anulowano. Wydatek nie został zapisany.");
  }

  async function handleApprove() {
    if (!pendingExpense || saving) {
      return;
    }

    setSaving(true);

    try {
      await createExpenseFromAi(pendingExpense);

      setPendingExpense(null);

      addMessage(
        "assistant",
        `Wydatek "${pendingExpense.description}" ` +
          `na kwotę ${pendingExpense.amount.toFixed(2)} ` +
          `${pendingExpense.currency} został zapisany!`,
      );
    } catch (error) {
      addMessage(
        "assistant",
        error instanceof Error
          ? `Nie udało się zapisać wydatku: ${error.message}`
          : "Nie udało się zapisać wydatku.",
      );
    } finally {
      setSaving(false);
    }
  }

  const isEmpty = messages.length === 0;

  return (
    <div className="mx-auto flex w-full max-w-2xl flex-col overflow-hidden rounded-2xl border border-[#353A50] bg-[#1B2032] text-[#E4E7F0] shadow-xl shadow-black/20">
      {/* Zawartość chatu */}
      <div className="max-h-[420px] min-h-[200px] overflow-y-auto">
        <div className="flex flex-col px-5 py-5">
          {isEmpty ? (
            <div className="flex flex-col items-center py-4 text-center">
              <div className="mb-4 rounded-2xl bg-[#7775DD]/15 p-3">
                <Sparkles className="h-7 w-7 text-[#A5A2FF]" />
              </div>

              <h1 className="text-xl font-semibold tracking-tight text-[#F1F2F8]">
                Cześć! Jakie wydatki dziś dodajemy?
              </h1>

              <p className="mt-3 max-w-md text-sm leading-relaxed text-[#AEB6CA]">
                Opisz wydatek własnymi słowami. Rozpoznam grupę, kwotę i
                uczestników, a przed zapisaniem poproszę Cię o potwierdzenie.
              </p>

              <div className="mt-6 grid w-full gap-3 sm:grid-cols-2">
                {examples.map((example) => (
                  <button
                    key={example}
                    type="button"
                    onClick={() => setText(example)}
                    className="rounded-xl border border-[#353A50] bg-[#252B40] p-3 text-left text-sm leading-relaxed text-[#C5C9D6] transition-colors hover:border-[#7775DD] hover:bg-[#303650] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#7775DD]"
                  >
                    {example}
                  </button>
                ))}
              </div>
            </div>
          ) : (
            <div className="space-y-5">
              {messages.map((message) => (
                <div
                  key={message.id}
                  className={
                    message.role === "user"
                      ? "flex justify-end"
                      : "flex justify-start"
                  }
                >
                  {message.role === "user" ? (
                    <div className="max-w-[85%] rounded-2xl rounded-tr-sm bg-[#454476] px-4 py-3 text-sm leading-relaxed text-[#F1F2F8]">
                      <p className="whitespace-pre-wrap break-words">
                        {message.text}
                      </p>
                    </div>
                  ) : (
                    <div className="flex max-w-[90%] items-start gap-3">
                      <div className="rounded-lg bg-[#7775DD]/15 p-2">
                        <Bot className="h-4 w-4 text-[#A5A2FF]" />
                      </div>

                      <p className="pt-1 text-sm leading-relaxed text-[#C5C9D6] whitespace-pre-wrap break-words">
                        {message.text}
                      </p>
                    </div>
                  )}
                </div>
              ))}

              {loading && (
                <div className="flex items-center gap-3 text-sm text-[#AEB6CA]">
                  <Loader2 className="h-5 w-5 animate-spin text-[#A5A2FF]" />
                  Analizuję wydatek...
                </div>
              )}

              {pendingExpense && (
                <div className="rounded-2xl border border-[#454A63] bg-[#252B40] p-4 shadow-sm">
                  <div className="mb-4 flex items-center gap-2">
                    <div className="rounded-lg bg-[#7775DD]/15 p-2">
                      <Sparkles className="h-4 w-4 text-[#A5A2FF]" />
                    </div>

                    <h2 className="font-semibold text-[#F1F2F8]">
                      Rozpoznałem wydatek
                    </h2>
                  </div>

                  <div className="space-y-3 text-sm">
                    <div className="flex justify-between gap-4">
                      <span className="text-[#929AB0]">Opis</span>
                      <span className="text-right font-medium">
                        {pendingExpense.description}
                      </span>
                    </div>

                    <div className="flex justify-between gap-4">
                      <span className="text-[#929AB0]">Kwota</span>
                      <span className="text-right font-semibold text-[#C5C2FF]">
                        {pendingExpense.amount.toFixed(2)}{" "}
                        {pendingExpense.currency}
                      </span>
                    </div>

                    <div className="flex justify-between gap-4">
                      <span className="text-[#929AB0]">Grupa ID</span>
                      <span className="max-w-[65%] break-all text-right font-mono text-xs text-[#C5C9D6]">
                        {pendingExpense.groupId}
                      </span>
                    </div>

                    <div className="flex justify-between gap-4">
                      <span className="text-[#929AB0]">Płatnik ID</span>
                      <span className="max-w-[65%] break-all text-right font-mono text-xs text-[#C5C9D6]">
                        {pendingExpense.paidBy}
                      </span>
                    </div>

                    <div className="flex justify-between gap-4">
                      <span className="text-[#929AB0]">Uczestnicy</span>
                      <span className="text-[#E4E7F0]">
                        {pendingExpense.participants.length}
                      </span>
                    </div>
                  </div>

                  <div className="mt-5 border-t border-[#454A63] pt-4">
                    <p className="mb-4 text-sm font-medium text-[#F1F2F8]">
                      Czy chcesz zapisać ten wydatek?
                    </p>

                    <div className="flex flex-wrap gap-3">
                      <button
                        type="button"
                        onClick={() => void handleApprove()}
                        disabled={saving}
                        className="inline-flex items-center gap-2 rounded-lg bg-[#7775DD] px-4 py-2.5 text-sm font-medium text-white transition-colors hover:bg-[#8B89F0] disabled:cursor-not-allowed disabled:opacity-50"
                      >
                        {saving ? (
                          <>
                            <Loader2 className="h-4 w-4 animate-spin" />
                            Zapisuję...
                          </>
                        ) : (
                          <>
                            <Check className="h-4 w-4" />
                            Tak, zatwierdź
                          </>
                        )}
                      </button>

                      <button
                        type="button"
                        onClick={handleReject}
                        disabled={saving}
                        className="inline-flex items-center gap-2 rounded-lg border border-[#454A63] bg-[#303650] px-4 py-2.5 text-sm font-medium text-[#E4E7F0] transition-colors hover:bg-[#3A415D] disabled:cursor-not-allowed disabled:opacity-50"
                      >
                        <X className="h-4 w-4" />
                        Nie, anuluj
                      </button>
                    </div>
                  </div>
                </div>
              )}

              <div ref={bottomRef} />
            </div>
          )}
        </div>
      </div>

      {/* Pole wpisywania wiadomości */}
      <div className="border-t border-[#353A50] bg-[#1B2032] p-3">
        <div className="rounded-xl border border-[#454A63] bg-[#252B40] p-2 transition-colors focus-within:border-[#7775DD] focus-within:ring-1 focus-within:ring-[#7775DD]">
          <textarea
            value={text}
            onChange={(event) => setText(event.target.value)}
            placeholder="Opisz swój wydatek..."
            maxLength={1000}
            rows={2}
            disabled={loading || !!pendingExpense}
            className="w-full resize-none bg-transparent px-2 py-2 text-sm text-[#E4E7F0] outline-none placeholder:text-[#929AB0] disabled:opacity-50"
            onKeyDown={(event) => {
              if (
                event.key === "Enter" &&
                !event.shiftKey &&
                !event.nativeEvent.isComposing
              ) {
                event.preventDefault();
                void handleSend();
              }
            }}
          />

          <div className="flex items-center justify-between gap-3">
            <span className="px-2 text-xs text-[#929AB0]">
              Enter — wyślij · Shift+Enter — nowa linia
            </span>

            <button
              type="button"
              onClick={() => void handleSend()}
              disabled={loading || !text.trim() || !!pendingExpense}
              aria-label="Wyślij wiadomość"
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-[#7775DD] text-white transition-colors hover:bg-[#8B89F0] disabled:cursor-not-allowed disabled:opacity-40"
            >
              {loading ? (
                <Loader2 className="h-4 w-4 animate-spin" />
              ) : (
                <ArrowUp className="h-4 w-4" />
              )}
            </button>
          </div>
        </div>

        <p className="mt-2 text-center text-xs text-[#929AB0]">
          AI może się pomylić. Sprawdź dane przed zatwierdzeniem.
        </p>
      </div>
    </div>
  );
}
